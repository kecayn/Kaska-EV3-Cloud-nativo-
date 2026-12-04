package cl.mesatech.solicitudes.kafka;

import cl.mesatech.solicitudes.event.PrioridadNombreCambiadoEvent;
import cl.mesatech.solicitudes.event.SolicitudCreadaEvent;
import cl.mesatech.solicitudes.event.SolicitudEstadoCambiadoEvent;
import cl.mesatech.solicitudes.log.OperacionLogger;
import cl.mesatech.solicitudes.service.ProcesamientoEventosService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.adapter.ConsumerRecordMetadata;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.support.KafkaUtils;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * Tres listeners, uno por tópico, cada uno con su propio consumer group (lag medible por tópico).
 * Flujo de cada evento:
 *   DTO tipado -> validación jakarta -> (si inválido) RECHAZADO + tópico de rechazos, sin escritura
 *                                    -> (si válido) regla en service + commit RDS -> log PROCESADO
 * La concurrencia (1..3 hilos consumidores por grupo) se configura con KAFKA_CONCURRENCY*.
 */
@Component
public class EventosListeners {

    private final EventoValidator validator;
    private final RechazoHandler rechazos;
    private final ProcesamientoEventosService service;
    private final ProcesamientoSimulado simulado;
    private final OperacionLogger oplog;

    public EventosListeners(EventoValidator validator, RechazoHandler rechazos, ProcesamientoEventosService service,
                            ProcesamientoSimulado simulado, OperacionLogger oplog) {
        this.validator = validator;
        this.rechazos = rechazos;
        this.service = service;
        this.simulado = simulado;
        this.oplog = oplog;
    }

    // ---------------- Tópico 1: creación de solicitud ----------------
    @KafkaListener(id = "listener-atencion",
            topics = "${mesatech.kafka.topic-solicitud-creada}",
            groupId = "${mesatech.kafka.group-atencion}",
            concurrency = "${mesatech.kafka.concurrency-atencion}")
    public void onSolicitudCreada(@Payload SolicitudCreadaEvent evento,
                                  @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                                  @Header(name = KafkaHeaders.GROUP_ID, required = false) String grupo,
                                  ConsumerRecordMetadata meta) {
        ContextoKafka ctx = ctx(grupo, meta, key, evento == null ? null : evento.eventId());
        String keyEsperada = evento == null || evento.solicitudId() == null ? null : String.valueOf(evento.solicitudId());
        procesar(ctx, evento, keyEsperada, () -> service.procesarCreacion(evento, ctx));
    }

    // ---------------- Tópico 2: cambio de estado ----------------
    @KafkaListener(id = "listener-seguimiento",
            topics = "${mesatech.kafka.topic-solicitud-estado}",
            groupId = "${mesatech.kafka.group-seguimiento}",
            concurrency = "${mesatech.kafka.concurrency-seguimiento}")
    public void onEstadoCambiado(@Payload SolicitudEstadoCambiadoEvent evento,
                                 @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                                 @Header(name = KafkaHeaders.GROUP_ID, required = false) String grupo,
                                 ConsumerRecordMetadata meta) {
        ContextoKafka ctx = ctx(grupo, meta, key, evento == null ? null : evento.eventId());
        String keyEsperada = evento == null || evento.solicitudId() == null ? null : String.valueOf(evento.solicitudId());
        procesar(ctx, evento, keyEsperada, () -> service.procesarCambioEstado(evento, ctx));
    }

    // ---------------- Tópico 3: cambio de nombre de prioridad ----------------
    @KafkaListener(id = "listener-revision-prioridad",
            topics = "${mesatech.kafka.topic-prioridad-nombre}",
            groupId = "${mesatech.kafka.group-revision}",
            concurrency = "${mesatech.kafka.concurrency-revision}")
    public void onPrioridadRenombrada(@Payload PrioridadNombreCambiadoEvent evento,
                                      @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key,
                                      @Header(name = KafkaHeaders.GROUP_ID, required = false) String grupo,
                                      ConsumerRecordMetadata meta) {
        ContextoKafka ctx = ctx(grupo, meta, key, evento == null ? null : evento.eventId());
        String keyEsperada = evento == null || evento.prioridadId() == null ? null : String.valueOf(evento.prioridadId());
        procesar(ctx, evento, keyEsperada, () -> service.procesarCambioNombrePrioridad(evento, ctx));
    }

    // ---------------- común ----------------
    private ContextoKafka ctx(String grupo, ConsumerRecordMetadata meta, String key, String eventId) {
        String g = grupo != null ? grupo : KafkaUtils.getConsumerGroupId();
        return new ContextoKafka(g, meta.topic(), meta.partition(), meta.offset(), key, eventId);
    }

    private void procesar(ContextoKafka ctx, Object evento, String keyEsperada, Supplier<String> regla) {
        // 1) Validación del DTO ANTES de la regla de negocio
        List<EventoValidator.Violacion> violaciones = validator.validar(evento, ctx.key(), keyEsperada);
        if (!violaciones.isEmpty()) {
            rechazos.rechazar(ctx, evento, violaciones);
            return; // sin escritura de negocio; offset se confirma; el siguiente evento sigue su curso
        }
        // 2) (solo pruebas de lag) retardo artificial
        simulado.esperar();
        // 3) Regla + persistencia (transacción). Si falla por causa transitoria, la excepción sube
        //    al DefaultErrorHandler (reintento acotado y luego tópico de rechazos).
        String decision = regla.get();
        // 4) Log DESPUÉS de guardar
        boolean duplicado = ProcesamientoEventosService.DUPLICADO.equals(decision);
        oplog.registro(duplicado ? "WARN" : "INFO", duplicado ? "DUPLICADO_OMITIDO" : "PROCESADO")
                .grupo(ctx.grupo()).topico(ctx.topico()).particion(ctx.particion()).offset(ctx.offset())
                .key(ctx.key()).eventId(ctx.eventId())
                .dato("decision", decision)
                .dato("hilo", Thread.currentThread().getName())
                .log();
    }
}
