package cl.mesatech.solicitudes.event;

import jakarta.validation.constraints.*;

import java.time.Instant;

/**
 * DTO Tópico 1 — mesatech.solicitud.creada (3 particiones). Key = solicitudId.
 * Justificación de restricciones:
 *  - eventId: obligatorio, UUID v4 en texto (36 chars) para trazabilidad e idempotencia.
 *  - tipoEvento: valor fijo SOLICITUD_CREADA (evita procesar un evento de otro contrato en este tópico).
 *  - fechaEvento: obligatoria, no puede estar en el futuro (tolerancia de reloj 5 min).
 *  - solicitudId / categoriaId: obligatorios y positivos (IDs IDENTITY de MySQL).
 *  - prioridadCodigo: solo ALTA, MEDIA o BAJA (decide atención preferente vs normal).
 *  - estado: una solicitud recién creada siempre está en CREADA.
 *  - No incluye datos personales (ni nombre, ni correo, ni descripción libre).
 */
public record SolicitudCreadaEvent(
        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                 message = "debe ser un UUID")
        String eventId,

        @NotNull(message = "es obligatorio")
        @Pattern(regexp = "^SOLICITUD_CREADA$", message = "debe ser SOLICITUD_CREADA")
        String tipoEvento,

        @NotNull(message = "es obligatorio")
        @PastOrPresent(message = "no puede estar en el futuro")
        Instant fechaEvento,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser mayor que 0")
        Long solicitudId,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser mayor que 0")
        Long categoriaId,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^(ALTA|MEDIA|BAJA)$", message = "debe ser ALTA, MEDIA o BAJA")
        String prioridadCodigo,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^CREADA$", message = "una solicitud nueva debe estar en CREADA")
        String estado
) {
    public static final String TIPO = "SOLICITUD_CREADA";
}
