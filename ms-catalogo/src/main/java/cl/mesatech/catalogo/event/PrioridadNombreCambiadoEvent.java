package cl.mesatech.catalogo.event;

import java.time.Instant;

/**
 * Contrato Kafka — Tópico 3: mesatech.prioridad.nombre-cambiado (3 particiones).
 * Key = prioridadId (todos los cambios de la misma prioridad van a la misma partición, en orden).
 * El consumidor (ms-solicitudes) valida este mismo contrato con jakarta.validation.
 */
public record PrioridadNombreCambiadoEvent(
        String eventId,
        String tipoEvento,
        Instant fechaEvento,
        Long prioridadId,
        String codigo,
        String nombreAnterior,
        String nombreNuevo
) {
    public static final String TIPO = "PRIORIDAD_NOMBRE_CAMBIADO";
}
