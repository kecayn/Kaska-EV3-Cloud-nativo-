package cl.mesatech.solicitudes.kafka;

/** El dato quedó guardado en RDS Solicitudes, pero Kafka no confirmó el evento. */
public class PublicacionNoConfirmadaException extends RuntimeException {

    private final Long entidadId;
    private final String eventId;

    public PublicacionNoConfirmadaException(Long entidadId, String eventId, String motivo, Throwable causa) {
        super(motivo, causa);
        this.entidadId = entidadId;
        this.eventId = eventId;
    }

    public Long getEntidadId() { return entidadId; }
    public String getEventId() { return eventId; }
}
