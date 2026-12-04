package cl.mesatech.solicitudes.kafka;

/** Metadatos del registro Kafka que se está procesando (para log operativo y trazabilidad en RDS). */
public record ContextoKafka(String grupo, String topico, int particion, long offset, String key, String eventId) { }
