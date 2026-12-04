package cl.mesatech.solicitudes.event;

import cl.mesatech.solicitudes.domain.EstadoSolicitud;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;

import java.time.Instant;

/**
 * DTO Tópico 2 — mesatech.solicitud.estado-cambiado (3 particiones). Key = solicitudId
 * (misma key que el tópico 1: todos los eventos de una solicitud quedan ordenados en una partición).
 * Restricciones:
 *  - estadoAnterior / estadoNuevo: obligatorios y dentro del flujo EP1
 *    (CREADA, ASIGNADA, EN_PROCESO, RESUELTA, CERRADA, CANCELADA).
 *  - Deben ser distintos y la transición debe estar permitida (p.ej. no se resuelve sin EN_PROCESO).
 */
public record SolicitudEstadoCambiadoEvent(
        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                 message = "debe ser un UUID")
        String eventId,

        @NotNull(message = "es obligatorio")
        @Pattern(regexp = "^SOLICITUD_ESTADO_CAMBIADO$", message = "debe ser SOLICITUD_ESTADO_CAMBIADO")
        String tipoEvento,

        @NotNull(message = "es obligatorio")
        @PastOrPresent(message = "no puede estar en el futuro")
        Instant fechaEvento,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser mayor que 0")
        Long solicitudId,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^(CREADA|ASIGNADA|EN_PROCESO|RESUELTA|CERRADA|CANCELADA)$",
                 message = "estado desconocido")
        String estadoAnterior,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^(CREADA|ASIGNADA|EN_PROCESO|RESUELTA|CERRADA|CANCELADA)$",
                 message = "estado desconocido")
        String estadoNuevo
) {
    public static final String TIPO = "SOLICITUD_ESTADO_CAMBIADO";

    /** Regla de contrato: la transición debe existir en el flujo (se evalúa solo si ambos estados son válidos). */
    @JsonIgnore
    @AssertTrue(message = "transición de estado no permitida por el flujo")
    public boolean isTransicionPermitida() {
        EstadoSolicitud anterior = parse(estadoAnterior);
        EstadoSolicitud nuevo = parse(estadoNuevo);
        if (anterior == null || nuevo == null) {
            return true; // el @Pattern ya reporta el campo inválido
        }
        return anterior.puedePasarA(nuevo);
    }

    private static EstadoSolicitud parse(String s) {
        try {
            return s == null ? null : EstadoSolicitud.valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
