package cl.mesatech.catalogo.web;

import cl.mesatech.catalogo.messaging.PublicacionNoConfirmadaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    /** P7: broker caído o sin confirmación. Respuesta controlada: el registro PUEDE haber quedado en RDS. */
    @ExceptionHandler(PublicacionNoConfirmadaException.class)
    public ResponseEntity<Map<String, Object>> publicacion(PublicacionNoConfirmadaException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "PUBLICACION_NO_CONFIRMADA");
        body.put("broker", e.getBroker());
        body.put("entidadId", e.getEntidadId());
        body.put("eventId", e.getEventId());
        body.put("motivo", e.getMessage());
        body.put("estadoDelRegistro", "El registro quedó GUARDADO en RDS Catálogo, pero el evento no fue confirmado. "
                + "No se revirtió automáticamente. Consulte RDS Catálogo y reintente/escale.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> validacion(MethodArgumentNotValidException e) {
        List<Map<String, String>> errores = e.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("campo", f.getField(), "motivo", String.valueOf(f.getDefaultMessage())))
                .toList();
        return ResponseEntity.badRequest().body(Map.of("error", "VALIDACION", "detalles", errores));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", String.valueOf(e.getReason())));
    }
}
