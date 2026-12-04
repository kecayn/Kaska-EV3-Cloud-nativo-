package cl.mesatech.solicitudes.rabbit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * El consumidor NO declara la cola (la crea setup-rabbitmq.sh) => el usuario consumidor solo necesita
 * permiso de lectura sobre la cola. El converter usa el tipo del parámetro del listener
 * (ignora el __TypeId__ del publicador, que pertenece a otro paquete).
 */
@Configuration
public class RabbitConfig {

    @Bean
    public MessageConverter rabbitJsonConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter c = new Jackson2JsonMessageConverter(objectMapper);
        c.setAlwaysConvertToInferredType(true);
        return c;
    }
}
