package cl.mesatech.catalogo.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * El exchange, la cola y el binding NO se declaran desde la aplicación: se crean con
 * infra/rabbitmq/setup-rabbitmq.sh, para que el usuario publicador no necesite permiso "configure".
 * RabbitTemplate se autoconfigura con publisher-confirm-type=correlated, publisher-returns y mandatory.
 */
@Configuration
public class RabbitConfig {

    @Bean
    public MessageConverter rabbitJsonConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
