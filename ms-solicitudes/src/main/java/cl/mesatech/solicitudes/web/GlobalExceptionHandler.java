package cl.mesatech.solicitudes.web;

import cl.mesatech.solicitudes.kafka.PublicacionNoConfirmadaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(PublicacionNoConfirmadaException.class)
    public ResponseEntity<Map<String, Object>> publicacion(PublicacionNoConfirmadaException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "PUBLICACION_NO_CONFIRMADA");
        body.put("broker", "Kafka");
        body.put("solicitudId", e.getEntidadId());
        body.put("eventId", e.getEventId());
        body.put("motivo", e.getMessage());
        body.put("estadoDelRegistro", "La operación quedó GUARDADA en RDS Solicitudes, pero el evento no fue confirmado. "
                + "No se revirtió automáticamente.");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> validacion(MethodArgumentNotValidException e) {
        List<Map<String, String>> errores = e.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("campo", f.getField(), "motivo", String.valueOf(f.getDefaultMessage())))
                .toList();
        return ResponseEntity.badRequest().body(Map.of("error", "VALIDACION", "detalles", errores));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> ilegible(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("error", "CUERPO_INVALIDO",
                "detalle", "JSON mal formado o valor no admitido (p.ej. estado desconocido)"));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, Object>> header(MissingRequestHeaderException e) {
        return ResponseEntity.badRequest().body(Map.of("error", "FALTA_HEADER", "header", e.getHeaderName()));
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> concurrencia(ObjectOptimisticLockingFailureException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "CONFLICTO_CONCURRENCIA",
                "detalle", "La solicitud fue modificada por otro operador; vuelva a consultarla"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("error", String.valueOf(e.getReason())));
    }
}
