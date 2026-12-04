package cl.mesatech.catalogo.messaging;

import cl.mesatech.catalogo.event.CategoriaCreadaEvent;
import cl.mesatech.catalogo.log.OperacionLogger;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Publicador RabbitMQ de "categoria.creada" con:
 *  - mensaje persistente (deliveryMode=PERSISTENT) y messageId = eventId,
 *  - confirmación del broker (publisher confirms, correlated) con timeout,
 *  - detección de retorno (mandatory=true) si el exchange no tiene ruta hacia la cola,
 *  - manejo controlado si el broker no está disponible.
 */
@Component
public class CategoriaPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final OperacionLogger oplog;
    private final String exchange;
    private final String routingKey;
    private final long confirmTimeoutSeconds;

    public CategoriaPublisher(RabbitTemplate rabbitTemplate,
                              OperacionLogger oplog,
                              @Value("${mesatech.rabbit.exchange}") String exchange,
                              @Value("${mesatech.rabbit.routing-key}") String routingKey,
                              @Value("${mesatech.rabbit.confirm-timeout-seconds}") long confirmTimeoutSeconds) {
        this.rabbitTemplate = rabbitTemplate;
        this.oplog = oplog;
        this.exchange = exchange;
        this.routingKey = routingKey;
        this.confirmTimeoutSeconds = confirmTimeoutSeconds;
    }

    public void publicar(CategoriaCreadaEvent evento) {
        CorrelationData correlation = new CorrelationData(evento.eventId());
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, evento, mensaje -> {
                mensaje.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                mensaje.getMessageProperties().setMessageId(evento.eventId());
                mensaje.getMessageProperties().setContentType("application/json");
                return mensaje;
            }, correlation);

            CorrelationData.Confirm confirm = correlation.getFuture().get(confirmTimeoutSeconds, TimeUnit.SECONDS);
            ReturnedMessage devuelto = correlation.getReturned();

            if (devuelto != null) {
                throw fallo(evento, "Mensaje devuelto por el broker (sin ruta a la cola): "
                        + devuelto.getReplyCode() + " " + devuelto.getReplyText(), null);
            }
            if (!confirm.isAck()) {
                throw fallo(evento, "Broker respondió NACK: " + confirm.getReason(), null);
            }

            oplog.registro("INFO", "RABBIT_PUBLICACION_CONFIRMADA")
                    .topico(exchange + "/" + routingKey)
                    .key(String.valueOf(evento.categoriaId()))
                    .eventId(evento.eventId())
                    .dato("categoriaId", evento.categoriaId())
                    .log();

        } catch (PublicacionNoConfirmadaException e) {
            throw e;
        } catch (AmqpException e) {
            throw fallo(evento, "RabbitMQ no disponible: " + e.getClass().getSimpleName(), e);
        } catch (java.util.concurrent.TimeoutException e) {
            throw fallo(evento, "Sin confirmación del broker en " + confirmTimeoutSeconds + " s", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw fallo(evento, "Publicación interrumpida", e);
        } catch (java.util.concurrent.ExecutionException e) {
            throw fallo(evento, "Error esperando confirmación: " + e.getCause(), e);
        }
    }

    private PublicacionNoConfirmadaException fallo(CategoriaCreadaEvent evento, String motivo, Throwable causa) {
        oplog.registro("ERROR", "RABBIT_PUBLICACION_FALLIDA")
                .topico(exchange + "/" + routingKey)
                .key(String.valueOf(evento.categoriaId()))
                .eventId(evento.eventId())
                .dato("categoriaId", evento.categoriaId())
                .dato("motivo", motivo)
                .log();
        return new PublicacionNoConfirmadaException("RabbitMQ", evento.categoriaId(), evento.eventId(), motivo, causa);
    }
}
