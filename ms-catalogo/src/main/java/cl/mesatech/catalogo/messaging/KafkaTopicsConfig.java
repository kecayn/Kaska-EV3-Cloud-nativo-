package cl.mesatech.catalogo.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Asegura que el tópico 3 exista con EXACTAMENTE 3 particiones (si ya existe, no lo modifica).
 * El broker tiene auto.create.topics.enable=false para evitar tópicos creados con 1 partición.
 */
@Configuration
public class KafkaTopicsConfig {

    @Bean
    public NewTopic topicoPrioridadNombre(@Value("${mesatech.kafka.topic-prioridad-nombre}") String nombre,
                                          @Value("${mesatech.kafka.partitions}") int particiones,
                                          @Value("${mesatech.kafka.replicas}") short replicas) {
        return TopicBuilder.name(nombre).partitions(particiones).replicas(replicas).build();
    }
}
