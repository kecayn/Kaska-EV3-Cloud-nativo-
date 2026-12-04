package cl.mesatech.solicitudes.web;

import cl.mesatech.solicitudes.domain.*;
import cl.mesatech.solicitudes.service.SolicitudFacade;
import cl.mesatech.solicitudes.service.SolicitudService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;

/**
 * API interna de Solicitudes. Solo la invoca el BFF (security group). El BFF ya validó el JWT y el rol,
 * y envía el identificador del usuario (claim oid) en el header X-User-Id.
 */
@RestController
public class SolicitudController {

    private final SolicitudService service;
    private final SolicitudFacade facade;
    private final AtencionSolicitudRepository atenciones;
    private final SeguimientoSolicitudRepository seguimientos;
    private final RevisionPrioridadRepository revisiones;
    private final EventoProcesadoRepository procesados;

    public SolicitudController(SolicitudService service, SolicitudFacade facade,
                               AtencionSolicitudRepository atenciones, SeguimientoSolicitudRepository seguimientos,
                               RevisionPrioridadRepository revisiones, EventoProcesadoRepository procesados) {
        this.service = service;
        this.facade = facade;
        this.atenciones = atenciones;
        this.seguimientos = seguimientos;
        this.revisiones = revisiones;
        this.procesados = procesados;
    }

    public record CrearSolicitudRequest(
            @NotBlank @Size(min = 5, max = 120) String titulo,
            @NotBlank @Size(min = 10, max = 2000) String descripcion,
            @NotNull @Positive Long categoriaId,
            @NotBlank @Pattern(regexp = "^(ALTA|MEDIA|BAJA)$", message = "debe ser ALTA, MEDIA o BAJA") String prioridadCodigo) { }

    public record CambiarEstadoRequest(@NotNull EstadoSolicitud estado) { }

    public record SolicitudV1(Long id, String titulo, String descripcion, Long categoriaId, String prioridadCodigo,
                              String estado, Instant fechaCreacion) {
        static SolicitudV1 de(Solicitud s) {
            return new SolicitudV1(s.getId(), s.getTitulo(), s.getDescripcion(), s.getCategoriaId(),
                    s.getPrioridadCodigo(), s.getEstado().name(), s.getFechaCreacion());
        }
    }

    // ============================ v1 ============================

    @PostMapping("/v1/solicitudes")
    public ResponseEntity<Map<String, Object>> crear(@RequestHeader("X-User-Id") String userId,
                                                     @Valid @RequestBody CrearSolicitudRequest req) {
        SolicitudFacade.Resultado r = facade.crear(req.titulo(), req.descripcion(), req.categoriaId(),
                req.prioridadCodigo(), userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(respuestaEvento(r));
    }

    @GetMapping("/v1/solicitudes/mias")
    public List<SolicitudV1> mias(@RequestHeader("X-User-Id") String userId) {
        return service.mias(userId).stream().map(SolicitudV1::de).toList();
    }

    @GetMapping("/v1/solicitudes")
    public List<SolicitudV1> todas() {
        return service.todas().stream().map(SolicitudV1::de).toList();
    }

    @PatchMapping("/v1/solicitudes/{id}/estado")
    public Map<String, Object> cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambiarEstadoRequest req) {
        return respuestaEvento(facade.cambiarEstado(id, req.estado()));
    }

    /** Copia local de categorías (recibidas por RabbitMQ). React la usa para saber si ya está disponible. */
    @GetMapping("/v1/solicitudes/categorias")
    public List<Map<String, Object>> categoriasLocales() {
        return service.categoriasLocales().stream().map(c -> Map.<String, Object>of(
                "categoriaId", c.getCategoriaId(), "nombre", c.getNombre(),
                "eventId", c.getEventId(), "fechaRecepcion", c.getFechaRecepcion())).toList();
    }

    @GetMapping("/v1/solicitudes/prioridades")
    public List<Map<String, Object>> prioridadesLocales() {
        return service.prioridadesLocales().stream().map(p -> Map.<String, Object>of(
                "prioridadId", p.getPrioridadId(), "codigo", p.getCodigo(), "nombre", p.getNombre())).toList();
    }

    // ============================ v2 ============================

    /** v2 de "mis solicitudes": agrega tipo de atención (tópico 1) y último seguimiento (tópico 2). */
    @GetMapping("/v2/solicitudes/mias")
    public Map<String, Object> miasV2(@RequestHeader("X-User-Id") String userId) {
        List<Map<String, Object>> items = service.mias(userId).stream().map(this::enriquecer).toList();
        return Map.of("version", "v2", "total", items.size(), "items", items);
    }

    @GetMapping("/v2/solicitudes")
    public Map<String, Object> todasV2() {
        List<Map<String, Object>> items = service.todas().stream().map(this::enriquecer).toList();
        return Map.of("version", "v2", "total", items.size(), "items", items);
    }

    /** Historial completo de una solicitud: atención + seguimientos (con partición/offset). */
    @GetMapping("/v2/solicitudes/{id}/seguimiento")
    public Map<String, Object> seguimiento(@PathVariable Long id) {
        Solicitud s = service.obtener(id);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("solicitud", SolicitudV1.de(s));
        body.put("atencion", atenciones.findFirstBySolicitudIdOrderByIdDesc(id).orElse(null));
        body.put("seguimiento", seguimientos.findBySolicitudIdOrderByIdAsc(id));
        return body;
    }

    /** Vista del operador: solicitudes identificadas para atención preferente. */
    @GetMapping("/v2/solicitudes/atencion-preferente")
    public List<AtencionSolicitud> preferentes() {
        return atenciones.findByTipoAtencionOrderByIdDesc(AtencionSolicitud.TipoAtencion.PREFERENTE);
    }

    /** Vista del responsable del catálogo: cambios de nombre de prioridad y su clasificación. */
    @GetMapping("/v2/solicitudes/revisiones-prioridad")
    public List<RevisionPrioridad> revisionesPrioridad() {
        return revisiones.findAllByOrderByIdDesc();
    }

    /** Producción: buscar un eventId procesado en RDS Solicitudes. */
    @GetMapping("/v2/operacion/eventos/{eventId}")
    public EventoProcesado evento(@PathVariable String eventId) {
        return procesados.findById(eventId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "eventId no procesado (revise el log: puede haber sido RECHAZADO o estar pendiente por lag)"));
    }

    // ============================ util ============================

    private Map<String, Object> enriquecer(Solicitud s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("titulo", s.getTitulo());
        m.put("categoriaId", s.getCategoriaId());
        m.put("prioridadCodigo", s.getPrioridadCodigo());
        m.put("estado", s.getEstado().name());
        m.put("fechaCreacion", s.getFechaCreacion());
        m.put("tipoAtencion", atenciones.findFirstBySolicitudIdOrderByIdDesc(s.getId())
                .map(a -> a.getTipoAtencion().name()).orElse("PENDIENTE"));
        m.put("ultimoSeguimiento", seguimientos.findFirstBySolicitudIdOrderByIdDesc(s.getId())
                .map(x -> x.getResultado().name()).orElse(null));
        return m;
    }

    private Map<String, Object> respuestaEvento(SolicitudFacade.Resultado r) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("solicitud", SolicitudV1.de(r.solicitud()));
        if (r.estadoAnterior() != null) {
            body.put("estadoAnterior", r.estadoAnterior());
        }
        body.put("eventId", r.eventId());
        body.put("kafka", Map.of("particion", r.particion(), "offset", r.offset(),
                "key", String.valueOf(r.solicitud().getId())));
        return body;
    }
}
