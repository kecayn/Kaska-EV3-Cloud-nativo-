package cl.mesatech.solicitudes.rabbit;

import cl.mesatech.solicitudes.domain.CategoriaLocal;
import cl.mesatech.solicitudes.domain.CategoriaLocalRepository;
import cl.mesatech.solicitudes.event.CategoriaCreadaEvent;
import cl.mesatech.solicitudes.log.OperacionLogger;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consumidor RabbitMQ (EP2). Ack AUTO: Spring confirma el mensaje SOLO cuando este método retorna,
 * es decir, después de guardar la copia en RDS Solicitudes. Si el guardado falla, la excepción se propaga
 * y se aplica el reintento acotado configurado (3 intentos); luego el mensaje se rechaza sin re-encolar.
 */
@Component
public class CategoriaConsumer {

    private final CategoriaLocalRepository categorias;
    private final OperacionLogger oplog;

    public CategoriaConsumer(CategoriaLocalRepository categorias, OperacionLogger oplog) {
        this.categorias = categorias;
        this.oplog = oplog;
    }

    @RabbitListener(id = "consumidor-categorias", queues = "${mesatech.rabbit.queue}")
    @Transactional
    public void recibir(CategoriaCreadaEvent evento) {
        if (evento == null || evento.categoriaId() == null || evento.nombre() == null || evento.nombre().isBlank()
                || evento.eventId() == null || evento.fechaEvento() == null) {
            oplog.registro("WARN", "RABBIT_MENSAJE_RECHAZADO")
                    .topico("solicitudes.catalogo.queue")
                    .eventId(evento == null ? null : evento.eventId())
                    .dato("motivo", "contrato incompleto (categoriaId, nombre, eventId, fechaEvento)")
                    .log();
            throw new AmqpRejectAndDontRequeueException("Contrato de categoría inválido");
        }
        if (categorias.existsById(evento.categoriaId())) {
            oplog.registro("WARN", "RABBIT_DUPLICADO_OMITIDO")
                    .topico("solicitudes.catalogo.queue")
                    .key(String.valueOf(evento.categoriaId())).eventId(evento.eventId()).log();
            return;
        }
        categorias.save(new CategoriaLocal(evento.categoriaId(), evento.nombre(), evento.eventId(), evento.fechaEvento()));
        categorias.flush(); // fuerza el INSERT dentro del método: si falla, no hay ack
        oplog.registro("INFO", "RABBIT_CONSUMO_GUARDADO")
                .topico("solicitudes.catalogo.queue")
                .key(String.valueOf(evento.categoriaId())).eventId(evento.eventId())
                .dato("tabla", "categoria_local")
                .log();
    }
}
