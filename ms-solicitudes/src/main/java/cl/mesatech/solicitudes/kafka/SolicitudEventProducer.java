package cl.mesatech.solicitudes.kafka;

import cl.mesatech.solicitudes.event.SolicitudCreadaEvent;
import cl.mesatech.solicitudes.event.SolicitudEstadoCambiadoEvent;
import cl.mesatech.solicitudes.log.OperacionLogger;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Productor de los tópicos 1 y 2. Key = solicitudId en ambos: todos los eventos de una misma
 * solicitud caen en la misma partición y se consumen en orden (creación -> cambios de estado).
 */
@Component
public class SolicitudEventProducer {

    private final KafkaTemplate<String, String> template;
    private final ObjectMapper mapper;
    private final OperacionLogger oplog;
    private final String topicoCreada;
    private final String topicoEstado;
    private final long timeoutSeconds;

    public SolicitudEventProducer(KafkaTemplate<String, String> template, ObjectMapper mapper, OperacionLogger oplog,
                                  @Value("${mesatech.kafka.topic-solicitud-creada}") String topicoCreada,
                                  @Value("${mesatech.kafka.topic-solicitud-estado}") String topicoEstado,
                                  @Value("${mesatech.kafka.send-timeout-seconds}") long timeoutSeconds) {
        this.template = template;
        this.mapper = mapper;
        this.oplog = oplog;
        this.topicoCreada = topicoCreada;
        this.topicoEstado = topicoEstado;
        this.timeoutSeconds = timeoutSeconds;
    }

    public RecordMetadata publicarCreada(SolicitudCreadaEvent e) {
        return enviar(topicoCreada, e.solicitudId(), e.eventId(), e.tipoEvento(), e);
    }

    public RecordMetadata publicarEstado(SolicitudEstadoCambiadoEvent e) {
        return enviar(topicoEstado, e.solicitudId(), e.eventId(), e.tipoEvento(), e);
    }

    private RecordMetadata enviar(String topico, Long solicitudId, String eventId, String tipo, Object evento) {
        String key = String.valueOf(solicitudId);
        try {
            String json = mapper.writeValueAsString(evento);
            RecordMetadata md = template.send(topico, key, json).get(timeoutSeconds, TimeUnit.SECONDS).getRecordMetadata();
            oplog.registro("INFO", "ENVIO_CONFIRMADO")
                    .topico(md.topic()).particion(md.partition()).offset(md.offset())
                    .key(key).eventId(eventId).dato("tipoEvento", tipo).log();
            return md;
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            String motivo = "Kafka no confirmó el envío: " + ex.getClass().getSimpleName();
            oplog.registro("ERROR", "ENVIO_FALLIDO")
                    .topico(topico).key(key).eventId(eventId).dato("tipoEvento", tipo).dato("motivo", motivo).log();
            throw new PublicacionNoConfirmadaException(solicitudId, eventId, motivo, ex);
        }
    }
}
