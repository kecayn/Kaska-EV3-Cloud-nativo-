package cl.mesatech.solicitudes.kafka;

import cl.mesatech.solicitudes.log.OperacionLogger;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.KafkaUtils;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.kafka.support.converter.StringJsonMessageConverter;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Configuración Kafka de ms-solicitudes.
 *  - 4 tópicos con 3 particiones (3 de negocio + 1 de rechazos). NewTopic no modifica tópicos existentes.
 *  - StringJsonMessageConverter: el valor llega como String y Spring lo convierte al DTO tipado del
 *    parámetro del @KafkaListener (así los JSON de /samples-kafka se pueden publicar con kafka-console-producer).
 *  - DefaultErrorHandler: fallos TRANSITORIOS (p.ej. RDS caído) => reintento acotado (3 x 2 s) y luego
 *    se envía al tópico de rechazos. Fallos de conversión (JSON no convertible) NO se reintentan.
 *  - Los eventos que no cumplen la validación del DTO NO lanzan excepción: el listener los rechaza,
 *    los registra y los envía al tópico de rechazos; el offset avanza y el siguiente evento se procesa.
 */
@Configuration
public class KafkaConfig {

    @Value("${mesatech.kafka.partitions}") private int particiones;
    @Value("${mesatech.kafka.replicas}") private short replicas;

    @Bean NewTopic topicoSolicitudCreada(@Value("${mesatech.kafka.topic-solicitud-creada}") String n) {
        return TopicBuilder.name(n).partitions(particiones).replicas(replicas).build();
    }

    @Bean NewTopic topicoSolicitudEstado(@Value("${mesatech.kafka.topic-solicitud-estado}") String n) {
        return TopicBuilder.name(n).partitions(particiones).replicas(replicas).build();
    }

    @Bean NewTopic topicoPrioridadNombre(@Value("${mesatech.kafka.topic-prioridad-nombre}") String n) {
        return TopicBuilder.name(n).partitions(particiones).replicas(replicas).build();
    }

    @Bean NewTopic topicoRechazos(@Value("${mesatech.kafka.topic-rechazos}") String n) {
        return TopicBuilder.name(n).partitions(particiones).replicas(replicas).build();
    }

    /** Boot aplica este converter a la kafkaListenerContainerFactory autoconfigurada. */
    @Bean
    public RecordMessageConverter kafkaJsonConverter(ObjectMapper objectMapper) {
        return new StringJsonMessageConverter(objectMapper);
    }

    /** Boot aplica este CommonErrorHandler a la kafkaListenerContainerFactory autoconfigurada. */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> template,
                                                 OperacionLogger oplog,
                                                 @Value("${mesatech.kafka.topic-rechazos}") String topicoRechazos,
                                                 @Value("${mesatech.kafka.retry-interval-ms}") long intervalo,
                                                 @Value("${mesatech.kafka.retry-max-attempts}") long intentos) {

        DeadLetterPublishingRecoverer dlq = new DeadLetterPublishingRecoverer(template,
                (rec, ex) -> new TopicPartition(topicoRechazos, rec.partition()));

        ConsumerRecordRecoverer recoverer = (rec, ex) -> {
            Throwable causa = ex.getCause() != null ? ex.getCause() : ex;
            boolean conversion = causa.getClass().getSimpleName().contains("Conversion");
            oplog.registro(conversion ? "WARN" : "ERROR", conversion ? "RECHAZADO" : "FALLO_TRANSITORIO_AGOTADO")
                    .grupo(KafkaUtils.getConsumerGroupId())
                    .topico(rec.topic()).particion(rec.partition()).offset(rec.offset())
                    .key(rec.key() == null ? null : String.valueOf(rec.key()))
                    .dato("campo", conversion ? "payload" : null)
                    .dato("motivo", conversion ? "JSON no convertible al DTO: " + causa.getClass().getSimpleName()
                                               : "Reintentos agotados: " + causa.getClass().getSimpleName())
                    .dato("destino", topicoRechazos)
                    .log();
            dlq.accept(rec, ex);
        };

        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(intervalo, intentos));
        handler.setRetryListeners((rec, ex, intento) ->
                oplog.registro("WARN", "REINTENTO")
                        .grupo(KafkaUtils.getConsumerGroupId())
                        .topico(rec.topic()).particion(rec.partition()).offset(rec.offset())
                        .key(rec.key() == null ? null : String.valueOf(rec.key()))
                        .dato("intento", intento)
                        .dato("motivo", (ex.getCause() != null ? ex.getCause() : ex).getClass().getSimpleName())
                        .log());
        return handler;
    }
}
