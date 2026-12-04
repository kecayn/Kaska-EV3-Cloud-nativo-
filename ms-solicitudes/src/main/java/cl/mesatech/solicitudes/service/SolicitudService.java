package cl.mesatech.solicitudes.service;

import cl.mesatech.solicitudes.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** Operaciones de negocio sobre RDS Solicitudes (transacciones cortas; el evento se publica tras el commit). */
@Service
public class SolicitudService {

    private final SolicitudRepository solicitudes;
    private final CategoriaLocalRepository categorias;
    private final PrioridadLocalRepository prioridades;

    public SolicitudService(SolicitudRepository solicitudes, CategoriaLocalRepository categorias,
                            PrioridadLocalRepository prioridades) {
        this.solicitudes = solicitudes;
        this.categorias = categorias;
        this.prioridades = prioridades;
    }

    @Transactional
    public Solicitud crear(String titulo, String descripcion, Long categoriaId, String prioridadCodigo, String solicitanteId) {
        if (!categorias.existsById(categoriaId)) {
            // EP2: la categoría llega de forma asíncrona por RabbitMQ; puede no estar disponible aún.
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "La categoría " + categoriaId + " aún no está disponible en Solicitudes (copia local)");
        }
        if (prioridades.findByCodigo(prioridadCodigo).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Prioridad desconocida: " + prioridadCodigo);
        }
        return solicitudes.save(new Solicitud(titulo.trim(), descripcion.trim(), categoriaId, prioridadCodigo, solicitanteId));
    }

    public record CambioEstado(Solicitud solicitud, EstadoSolicitud anterior) { }

    @Transactional
    public CambioEstado cambiarEstado(Long id, EstadoSolicitud nuevo) {
        Solicitud s = solicitudes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Solicitud no encontrada"));
        EstadoSolicitud anterior = s.getEstado();
        if (!anterior.puedePasarA(nuevo)) {
            String detalle = nuevo == EstadoSolicitud.RESUELTA
                    ? "No se puede resolver una solicitud que no está EN_PROCESO"
                    : "Transición no permitida: " + anterior + " -> " + nuevo;
            throw new ResponseStatusException(HttpStatus.CONFLICT, detalle);
        }
        s.cambiarEstado(nuevo);
        return new CambioEstado(s, anterior);
    }

    @Transactional(readOnly = true)
    public List<Solicitud> mias(String solicitanteId) {
        return solicitudes.findBySolicitanteIdOrderByIdDesc(solicitanteId);
    }

    @Transactional(readOnly = true)
    public List<Solicitud> todas() {
        return solicitudes.findAllByOrderByIdDesc();
    }

    @Transactional(readOnly = true)
    public Solicitud obtener(Long id) {
        return solicitudes.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Solicitud no encontrada"));
    }

    @Transactional(readOnly = true)
    public List<CategoriaLocal> categoriasLocales() {
        return categorias.findAllByOrderByCategoriaIdAsc();
    }

    @Transactional(readOnly = true)
    public List<PrioridadLocal> prioridadesLocales() {
        return prioridades.findAll();
    }
}
