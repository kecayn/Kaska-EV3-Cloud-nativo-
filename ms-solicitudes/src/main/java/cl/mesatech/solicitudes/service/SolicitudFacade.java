package cl.mesatech.solicitudes.service;

import cl.mesatech.solicitudes.domain.EstadoSolicitud;
import cl.mesatech.solicitudes.domain.Solicitud;
import cl.mesatech.solicitudes.event.SolicitudCreadaEvent;
import cl.mesatech.solicitudes.event.SolicitudEstadoCambiadoEvent;
import cl.mesatech.solicitudes.kafka.SolicitudEventProducer;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/** La operación de negocio real (crear / cambiar estado) es la que origina el evento Kafka. */
@Service
public class SolicitudFacade {

    private final SolicitudService service;
    private final SolicitudEventProducer producer;

    public SolicitudFacade(SolicitudService service, SolicitudEventProducer producer) {
        this.service = service;
        this.producer = producer;
    }

    public record Resultado(Solicitud solicitud, String estadoAnterior, String eventId, int particion, long offset) { }

    public Resultado crear(String titulo, String descripcion, Long categoriaId, String prioridadCodigo, String solicitanteId) {
        Solicitud s = service.crear(titulo, descripcion, categoriaId, prioridadCodigo, solicitanteId); // commit
        SolicitudCreadaEvent e = new SolicitudCreadaEvent(UUID.randomUUID().toString(), SolicitudCreadaEvent.TIPO,
                Instant.now(), s.getId(), s.getCategoriaId(), s.getPrioridadCodigo(), s.getEstado().name());
        RecordMetadata md = producer.publicarCreada(e);
        return new Resultado(s, null, e.eventId(), md.partition(), md.offset());
    }

    public Resultado cambiarEstado(Long id, EstadoSolicitud nuevo) {
        SolicitudService.CambioEstado c = service.cambiarEstado(id, nuevo); // commit
        SolicitudEstadoCambiadoEvent e = new SolicitudEstadoCambiadoEvent(UUID.randomUUID().toString(),
                SolicitudEstadoCambiadoEvent.TIPO, Instant.now(), id, c.anterior().name(), nuevo.name());
        RecordMetadata md = producer.publicarEstado(e);
        return new Resultado(c.solicitud(), c.anterior().name(), e.eventId(), md.partition(), md.offset());
    }
}
