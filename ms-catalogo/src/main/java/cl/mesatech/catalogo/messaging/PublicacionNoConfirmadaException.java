package cl.mesatech.catalogo.messaging;

/**
 * Se lanza cuando el registro YA quedó guardado en RDS Catálogo pero el broker (RabbitMQ o Kafka)
 * no confirmó el evento. No se revierte automáticamente: la respuesta HTTP lo informa de forma controlada.
 */
public class PublicacionNoConfirmadaException extends RuntimeException {

    private final String broker;
    private final Long entidadId;
    private final String eventId;

    public PublicacionNoConfirmadaException(String broker, Long entidadId, String eventId, String motivo, Throwable causa) {
        super(motivo, causa);
        this.broker = broker;
        this.entidadId = entidadId;
        this.eventId = eventId;
    }

    public String getBroker() { return broker; }
    public Long getEntidadId() { return entidadId; }
    public String getEventId() { return eventId; }
}
