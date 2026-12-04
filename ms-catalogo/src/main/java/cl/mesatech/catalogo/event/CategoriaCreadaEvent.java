package cl.mesatech.catalogo.event;

import java.time.Instant;

/**
 * Contrato RabbitMQ (EP2). Exchange catalogo.exchange (direct, durable), routing key categoria.creada.
 * categoriaId es el ID ORIGINAL de RDS Catálogo: Solicitudes lo conserva como PK de su copia local.
 */
public record CategoriaCreadaEvent(
        String eventId,
        String tipoEvento,
        Instant fechaEvento,
        Long categoriaId,
        String nombre
) {
    public static final String TIPO = "CATEGORIA_CREADA";
}
