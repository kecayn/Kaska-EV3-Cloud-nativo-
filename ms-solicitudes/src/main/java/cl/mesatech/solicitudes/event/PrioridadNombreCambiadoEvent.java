package cl.mesatech.solicitudes.event;

import jakarta.validation.constraints.*;

import java.time.Instant;

/**
 * DTO Tópico 3 — mesatech.prioridad.nombre-cambiado (3 particiones). Key = prioridadId.
 * Lo produce ms-catalogo (dueño de las prioridades) y lo consume ms-solicitudes.
 * Restricciones:
 *  - prioridadId: obligatorio, positivo.
 *  - codigo: ALTA, MEDIA o BAJA (código estable; el nombre visible es lo que cambia).
 *  - nombreAnterior / nombreNuevo: obligatorios, 2..50 caracteres, solo letras (incluye tildes/ñ) y espacios.
 *    Se admiten espacios extra a propósito: la regla debe poder detectar "correcciones de formato".
 */
public record PrioridadNombreCambiadoEvent(
        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                 message = "debe ser un UUID")
        String eventId,

        @NotNull(message = "es obligatorio")
        @Pattern(regexp = "^PRIORIDAD_NOMBRE_CAMBIADO$", message = "debe ser PRIORIDAD_NOMBRE_CAMBIADO")
        String tipoEvento,

        @NotNull(message = "es obligatorio")
        @PastOrPresent(message = "no puede estar en el futuro")
        Instant fechaEvento,

        @NotNull(message = "es obligatorio")
        @Positive(message = "debe ser mayor que 0")
        Long prioridadId,

        @NotBlank(message = "es obligatorio")
        @Pattern(regexp = "^(ALTA|MEDIA|BAJA)$", message = "debe ser ALTA, MEDIA o BAJA")
        String codigo,

        @NotBlank(message = "es obligatorio")
        @Size(min = 2, max = 50, message = "debe tener entre 2 y 50 caracteres")
        @Pattern(regexp = "^[\\p{L} ]+$", message = "solo se admiten letras y espacios")
        String nombreAnterior,

        @NotBlank(message = "es obligatorio")
        @Size(min = 2, max = 50, message = "debe tener entre 2 y 50 caracteres")
        @Pattern(regexp = "^[\\p{L} ]+$", message = "solo se admiten letras y espacios")
        String nombreNuevo
) {
    public static final String TIPO = "PRIORIDAD_NOMBRE_CAMBIADO";
}
