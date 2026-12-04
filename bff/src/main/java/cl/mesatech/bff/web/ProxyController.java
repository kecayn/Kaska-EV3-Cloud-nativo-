package cl.mesatech.bff.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Enrutador del BFF. Llega aquí SOLO lo que SecurityConfig ya autorizó.
 *   /v1/catalogo/**, /v2/catalogo/**                    -> ms-catalogo     (EC2-3)
 *   /v1/solicitudes/**, /v2/solicitudes/**, /v2/operacion/** -> ms-solicitudes (EC2-4)
 * El BFF NO accede a RDS ni a los brokers: solo valida, autoriza y reenvía.
 * Al microservicio se le envía el identificador del usuario (claim oid) en X-User-Id, nunca el token.
 */
@RestController
public class ProxyController {

    private static final Logger log = LoggerFactory.getLogger(ProxyController.class);

    private final RestClient rest = RestClient.create();
    private final String catalogoUrl;
    private final String solicitudesUrl;

    public ProxyController(@Value("${mesatech.routes.catalogo-url}") String catalogoUrl,
                           @Value("${mesatech.routes.solicitudes-url}") String solicitudesUrl) {
        this.catalogoUrl = catalogoUrl;
        this.solicitudesUrl = solicitudesUrl;
    }

    /** Inspección de claims del token ya validado (útil para evidencias). No devuelve el token. */
    @GetMapping("/v1/me")
    public Map<String, Object> me(@AuthenticationPrincipal Jwt jwt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("oid", jwt.getClaimAsString("oid"));
        m.put("name", jwt.getClaimAsString("name"));
        m.put("roles", jwt.getClaimAsStringList("roles"));
        m.put("scp", jwt.getClaimAsString("scp"));
        m.put("aud", jwt.getAudience());
        m.put("iss", String.valueOf(jwt.getIssuer()));
        m.put("exp", jwt.getExpiresAt());
        return m;
    }

    @RequestMapping({"/v1/**", "/v2/**"})
    public ResponseEntity<String> reenviar(HttpServletRequest request,
                                           @RequestBody(required = false) String body,
                                           @AuthenticationPrincipal Jwt jwt) {
        String path = request.getRequestURI();
        String destino = destino(path);
        if (destino == null) {
            return json(HttpStatus.NOT_FOUND, "{\"error\":\"Ruta no existe en el BFF\"}");
        }
        String query = request.getQueryString();
        URI uri = URI.create(destino + path + (query == null ? "" : "?" + query));
        String requestId = UUID.randomUUID().toString();
        String userId = Optional.ofNullable(jwt.getClaimAsString("oid")).orElse(jwt.getSubject());

        try {
            RestClient.RequestBodySpec spec = rest.method(HttpMethod.valueOf(request.getMethod()))
                    .uri(uri)
                    .header("X-User-Id", userId)
                    .header("X-Request-Id", requestId);
            if (body != null && !body.isEmpty()) {
                spec = spec.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            ResponseEntity<String> r = spec.exchange((req, res) -> {
                byte[] bytes = res.getBody().readAllBytes();
                return ResponseEntity.status(res.getStatusCode())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(new String(bytes, StandardCharsets.UTF_8));
            });
            log.info("BFF requestId={} {} {} -> {} status={}", requestId, request.getMethod(), path, destino, r.getStatusCode().value());
            return r;
        } catch (ResourceAccessException e) {
            log.warn("BFF requestId={} microservicio no disponible: {}", requestId, destino);
            return json(HttpStatus.BAD_GATEWAY, "{\"error\":\"Microservicio no disponible\",\"requestId\":\"" + requestId + "\"}");
        }
    }

    private String destino(String path) {
        if (path.startsWith("/v1/catalogo") || path.startsWith("/v2/catalogo")) return catalogoUrl;
        if (path.startsWith("/v1/solicitudes") || path.startsWith("/v2/solicitudes") || path.startsWith("/v2/operacion")) return solicitudesUrl;
        return null;
    }

    private ResponseEntity<String> json(HttpStatus status, String body) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
