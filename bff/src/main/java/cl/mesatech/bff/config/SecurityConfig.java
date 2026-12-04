package cl.mesatech.bff.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.*;

/**
 * Seguridad del BFF (Spring Security OAuth2 Resource Server).
 * Valida en CADA request: firma (JWKS de Entra ID), issuer, audience, expiración/nbf y scope requerido.
 * Autoriza por app roles de Entra ID (claim "roles"): CLIENTE, OPERADOR, ADMINISTRADOR.
 */
@Configuration
public class SecurityConfig {

    private static final String CLIENTE = "CLIENTE";
    private static final String OPERADOR = "OPERADOR";
    private static final String ADMIN = "ADMINISTRADOR";

    @Value("${mesatech.security.issuer}") private String issuer;
    @Value("${mesatech.security.audiences}") private List<String> audiences;
    @Value("${mesatech.security.required-scope}") private String requiredScope;
    @Value("${mesatech.cors.allowed-origins}") private List<String> allowedOrigins;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(c -> c.disable())                       // API stateless con Bearer token
            .cors(Customizer.withDefaults())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET, "/v1/me").access(scope())

                // ---- Catálogo ----
                .requestMatchers(HttpMethod.GET, "/v1/catalogo/**", "/v2/catalogo/**").access(scope(CLIENTE, OPERADOR, ADMIN))
                .requestMatchers("/v1/catalogo/**", "/v2/catalogo/**").access(scope(ADMIN)) // POST/PUT/PATCH/DELETE

                // ---- Solicitudes ----
                .requestMatchers(HttpMethod.POST, "/v1/solicitudes").access(scope(CLIENTE, OPERADOR, ADMIN))
                .requestMatchers(HttpMethod.GET, "/v1/solicitudes/mias", "/v2/solicitudes/mias",
                        "/v1/solicitudes/categorias", "/v1/solicitudes/prioridades").access(scope(CLIENTE, OPERADOR, ADMIN))
                .requestMatchers(HttpMethod.GET, "/v1/solicitudes", "/v2/solicitudes").access(scope(OPERADOR, ADMIN))
                .requestMatchers(HttpMethod.PATCH, "/v1/solicitudes/*/estado").access(scope(OPERADOR, ADMIN))
                .requestMatchers(HttpMethod.GET, "/v2/solicitudes/*/seguimiento",
                        "/v2/solicitudes/atencion-preferente").access(scope(OPERADOR, ADMIN))
                .requestMatchers(HttpMethod.GET, "/v2/solicitudes/revisiones-prioridad").access(scope(ADMIN))
                .requestMatchers(HttpMethod.GET, "/v2/operacion/eventos/*").access(scope(OPERADOR, ADMIN))

                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.jwt(j -> j
                    .decoder(jwtDecoder())
                    .jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    /** scope requerido Y (si se indican) al menos uno de los roles. */
    private AuthorizationManager<RequestAuthorizationContext> scope(String... roles) {
        AuthorizationManager<RequestAuthorizationContext> conScope =
                AuthorityAuthorizationManager.hasAuthority("SCOPE_" + requiredScope);
        if (roles.length == 0) {
            return conScope;
        }
        AuthorizationManager<RequestAuthorizationContext> conRol = AuthorityAuthorizationManager.hasAnyRole(roles);
        return AuthorizationManagers.allOf(conScope, conRol);
    }

    /** Decoder: JWKS desde el issuer + validadores de issuer, exp/nbf (timestamp) y audience. */
    @Bean
    public JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = (NimbusJwtDecoder) JwtDecoders.fromIssuerLocation(issuer);
        OAuth2TokenValidator<Jwt> issuerYTiempo = JwtValidators.createDefaultWithIssuer(issuer);
        OAuth2TokenValidator<Jwt> audiencia = new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                aud -> aud != null && aud.stream().anyMatch(audiences::contains));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuerYTiempo, audiencia));
        return decoder;
    }

    /** "scp" (delegated scopes) => SCOPE_x ; "roles" (app roles) => ROLE_x */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        Converter<Jwt, Collection<GrantedAuthority>> authorities = jwt -> {
            List<GrantedAuthority> out = new ArrayList<>();
            String scp = jwt.getClaimAsString("scp");
            if (scp != null) {
                for (String s : scp.split(" ")) {
                    if (!s.isBlank()) out.add(new SimpleGrantedAuthority("SCOPE_" + s));
                }
            }
            List<String> roles = jwt.getClaimAsStringList("roles");
            if (roles != null) {
                roles.forEach(r -> out.add(new SimpleGrantedAuthority("ROLE_" + r)));
            }
            return out;
        };
        JwtAuthenticationConverter c = new JwtAuthenticationConverter();
        c.setJwtGrantedAuthoritiesConverter(authorities);
        c.setPrincipalClaimName("oid");
        return c;
    }

    /** Solo para pruebas locales (React -> BFF directo). En AWS el CORS lo resuelve API Gateway. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(allowedOrigins);
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
        src.registerCorsConfiguration("/**", cfg);
        return src;
    }
}
