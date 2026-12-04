package cl.mesatech.catalogo.service;

import cl.mesatech.catalogo.domain.Categoria;
import cl.mesatech.catalogo.domain.Prioridad;
import cl.mesatech.catalogo.event.CategoriaCreadaEvent;
import cl.mesatech.catalogo.event.PrioridadNombreCambiadoEvent;
import cl.mesatech.catalogo.messaging.CategoriaPublisher;
import cl.mesatech.catalogo.messaging.PrioridadEventProducer;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Orquesta: (1) operación de negocio con commit en RDS Catálogo, (2) publicación del evento.
 * Si (2) falla, se lanza PublicacionNoConfirmadaException: el dato quedó guardado y se informa.
 * (Sin outbox: fuera de alcance según EP2/EP3; se documenta el riesgo de inconsistencia.)
 */
@Service
public class CatalogoFacade {

    private final CatalogoService service;
    private final CategoriaPublisher rabbitPublisher;
    private final PrioridadEventProducer kafkaProducer;

    public CatalogoFacade(CatalogoService service, CategoriaPublisher rabbitPublisher, PrioridadEventProducer kafkaProducer) {
        this.service = service;
        this.rabbitPublisher = rabbitPublisher;
        this.kafkaProducer = kafkaProducer;
    }

    public record CategoriaCreada(Categoria categoria, String eventId) { }

    public CategoriaCreada crearCategoria(String nombre, String descripcion) {
        Categoria c = service.crearCategoria(nombre, descripcion); // commit en RDS Catálogo
        CategoriaCreadaEvent evento = new CategoriaCreadaEvent(
                UUID.randomUUID().toString(), CategoriaCreadaEvent.TIPO, Instant.now(), c.getId(), c.getNombre());
        rabbitPublisher.publicar(evento);
        return new CategoriaCreada(c, evento.eventId());
    }

    public record PrioridadRenombrada(Prioridad prioridad, String nombreAnterior, String eventId,
                                      Integer particion, Long offset) { }

    public PrioridadRenombrada renombrarPrioridad(Long id, String nuevoNombre) {
        CatalogoService.Renombre r = service.renombrarPrioridad(id, nuevoNombre); // commit
        if (r.prioridad() == null) {
            return new PrioridadRenombrada(null, r.nombreAnterior(), null, null, null);
        }
        Prioridad p = r.prioridad();
        PrioridadNombreCambiadoEvent evento = new PrioridadNombreCambiadoEvent(
                UUID.randomUUID().toString(), PrioridadNombreCambiadoEvent.TIPO, Instant.now(),
                p.getId(), p.getCodigo(), r.nombreAnterior(), p.getNombre());
        var md = kafkaProducer.publicar(evento);
        return new PrioridadRenombrada(p, r.nombreAnterior(), evento.eventId(), md.partition(), md.offset());
    }
}
