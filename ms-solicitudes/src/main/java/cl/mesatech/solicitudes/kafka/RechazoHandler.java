package cl.mesatech.solicitudes.kafka;

import cl.mesatech.solicitudes.log.OperacionLogger;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Rechazo de eventos que no cumplen el contrato:
 *  1) log WARN "RECHAZADO" con campo y motivo (sin escribir nada de negocio en RDS),
 *  2) copia al tópico de rechazos mesatech.eventos.rechazados (misma partición) con headers de origen.
 * El listener retorna normalmente => el offset se confirma y el siguiente evento (misma key) se procesa.
 */
@Component
public class RechazoHandler {

    private final KafkaTemplate<String, String> template;
    private final ObjectMapper mapper;
    private final OperacionLogger oplog;
    private final String topicoRechazos;

    public RechazoHandler(KafkaTemplate<String, String> template, ObjectMapper mapper, OperacionLogger oplog,
                          @Value("${mesatech.kafka.topic-rechazos}") String topicoRechazos) {
        this.template = template;
        this.mapper = mapper;
        this.oplog = oplog;
        this.topicoRechazos = topicoRechazos;
    }

    public void rechazar(ContextoKafka ctx, Object dto, List<EventoValidator.Violacion> violaciones) {
        String campos = violaciones.stream().map(EventoValidator.Violacion::campo).distinct()
                .collect(Collectors.joining(","));
        String motivos = violaciones.stream().map(v -> v.campo() + ": " + v.motivo())
                .collect(Collectors.joining("; "));

        oplog.registro("WARN", "RECHAZADO")
                .grupo(ctx.grupo()).topico(ctx.topico()).particion(ctx.particion()).offset(ctx.offset())
                .key(ctx.key()).eventId(ctx.eventId())
                .dato("campo", campos)
                .dato("motivo", motivos)
                .dato("destino", topicoRechazos)
                .log();

        try {
            String json = mapper.writeValueAsString(dto);
            ProducerRecord<String, String> rec = new ProducerRecord<>(topicoRechazos, ctx.particion(), ctx.key(), json);
            rec.headers().add("mesatech-origen-topico", ctx.topico().getBytes(StandardCharsets.UTF_8));
            rec.headers().add("mesatech-origen-particion", String.valueOf(ctx.particion()).getBytes(StandardCharsets.UTF_8));
            rec.headers().add("mesatech-origen-offset", String.valueOf(ctx.offset()).getBytes(StandardCharsets.UTF_8));
            rec.headers().add("mesatech-campo", campos.getBytes(StandardCharsets.UTF_8));
            rec.headers().add("mesatech-motivo", motivos.getBytes(StandardCharsets.UTF_8));
            template.send(rec).whenComplete((r, ex) -> {
                if (ex != null) {
                    oplog.registro("ERROR", "RECHAZO_NO_ENVIADO_A_TOPICO")
                            .topico(topicoRechazos).key(ctx.key()).eventId(ctx.eventId())
                            .dato("motivo", ex.getClass().getSimpleName()).log();
                }
            });
        } catch (Exception e) {
            oplog.registro("ERROR", "RECHAZO_NO_ENVIADO_A_TOPICO")
                    .topico(topicoRechazos).key(ctx.key()).eventId(ctx.eventId())
                    .dato("motivo", e.getClass().getSimpleName()).log();
        }
    }
}
