package cl.mesatech.catalogo.messaging;

import cl.mesatech.catalogo.event.PrioridadNombreCambiadoEvent;
import cl.mesatech.catalogo.log.OperacionLogger;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Productor Kafka del tópico 3. Key = prioridadId.
 * Espera el ack del broker (acks=all) y registra ENVIO_CONFIRMADO con partición/offset o ENVIO_FALLIDO.
 */
@Component
public class PrioridadEventProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper mapper;
    private final OperacionLogger oplog;
    private final String topico;
    private final long timeoutSeconds;

    public PrioridadEventProducer(KafkaTemplate<String, String> kafkaTemplate,
                                  ObjectMapper mapper,
                                  OperacionLogger oplog,
                                  @Value("${mesatech.kafka.topic-prioridad-nombre}") String topico,
                                  @Value("${mesatech.kafka.send-timeout-seconds}") long timeoutSeconds) {
        this.kafkaTemplate = kafkaTemplate;
        this.mapper = mapper;
        this.oplog = oplog;
        this.topico = topico;
        this.timeoutSeconds = timeoutSeconds;
    }

    public RecordMetadata publicar(PrioridadNombreCambiadoEvent evento) {
        String key = String.valueOf(evento.prioridadId());
        try {
            String json = mapper.writeValueAsString(evento);
            SendResult<String, String> r = kafkaTemplate.send(topico, key, json).get(timeoutSeconds, TimeUnit.SECONDS);
            RecordMetadata md = r.getRecordMetadata();
            oplog.registro("INFO", "ENVIO_CONFIRMADO")
                    .topico(md.topic()).particion(md.partition()).offset(md.offset())
                    .key(key).eventId(evento.eventId())
                    .dato("tipoEvento", evento.tipoEvento())
                    .log();
            return md;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw fallo(evento, key, "Envío interrumpido", e);
        } catch (Exception e) {
            throw fallo(evento, key, "Kafka no confirmó el envío: " + e.getClass().getSimpleName(), e);
        }
    }

    private PublicacionNoConfirmadaException fallo(PrioridadNombreCambiadoEvent evento, String key, String motivo, Throwable causa) {
        oplog.registro("ERROR", "ENVIO_FALLIDO")
                .topico(topico).key(key).eventId(evento.eventId())
                .dato("motivo", motivo)
                .log();
        return new PublicacionNoConfirmadaException("Kafka", evento.prioridadId(), evento.eventId(), motivo, causa);
    }
}
