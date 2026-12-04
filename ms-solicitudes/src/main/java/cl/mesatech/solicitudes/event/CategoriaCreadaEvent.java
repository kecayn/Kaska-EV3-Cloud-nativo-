package cl.mesatech.solicitudes.event;

import java.time.Instant;

/** Contrato RabbitMQ (EP2) recibido desde ms-catalogo: eventId, tipoEvento, fechaEvento, categoriaId, nombre. */
public record CategoriaCreadaEvent(
        String eventId,
        String tipoEvento,
        Instant fechaEvento,
        Long categoriaId,
        String nombre
) { }
