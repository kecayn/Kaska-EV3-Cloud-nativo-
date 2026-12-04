package cl.mesatech.catalogo.web;

import cl.mesatech.catalogo.domain.Categoria;
import cl.mesatech.catalogo.domain.Prioridad;
import cl.mesatech.catalogo.service.CatalogoFacade;
import cl.mesatech.catalogo.service.CatalogoService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * API interna del Catálogo. Solo es invocada por el BFF (security group): la autorización por rol
 * (ADMINISTRADOR para escribir) la aplica el BFF tras validar el JWT de Entra ID.
 */
@RestController
public class CatalogoController {

    private final CatalogoService service;
    private final CatalogoFacade facade;

    public CatalogoController(CatalogoService service, CatalogoFacade facade) {
        this.service = service;
        this.facade = facade;
    }

    public record CategoriaRequest(
            @NotBlank @Size(min = 3, max = 80) String nombre,
            @Size(max = 255) String descripcion) { }

    public record PrioridadNombreRequest(
            @NotBlank @Size(min = 2, max = 50)
            @Pattern(regexp = "^[\\p{L} ]+$", message = "solo letras y espacios") String nombre) { }

    public record CategoriaV1(Long id, String nombre, String descripcion) {
        static CategoriaV1 de(Categoria c) { return new CategoriaV1(c.getId(), c.getNombre(), c.getDescripcion()); }
    }

    public record CategoriaV2(Long id, String nombre, String descripcion, boolean activa,
                              Instant fechaCreacion, Instant fechaActualizacion) {
        static CategoriaV2 de(Categoria c) {
            return new CategoriaV2(c.getId(), c.getNombre(), c.getDescripcion(), c.isActiva(),
                    c.getFechaCreacion(), c.getFechaActualizacion());
        }
    }

    public record PrioridadDto(Long id, String codigo, String nombre, int nivel) {
        static PrioridadDto de(Prioridad p) { return new PrioridadDto(p.getId(), p.getCodigo(), p.getNombre(), p.getNivel()); }
    }

    // ------------------------- v1 -------------------------

    @GetMapping("/v1/catalogo/categorias")
    public List<CategoriaV1> listarV1() {
        return service.listarCategorias().stream().map(CategoriaV1::de).toList();
    }

    @PostMapping("/v1/catalogo/categorias")
    public ResponseEntity<Map<String, Object>> crear(@Valid @RequestBody CategoriaRequest req) {
        CatalogoFacade.CategoriaCreada r = facade.crearCategoria(req.nombre(), req.descripcion());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("categoria", CategoriaV1.de(r.categoria()));
        body.put("eventId", r.eventId());
        body.put("publicacion", "CONFIRMADA_POR_RABBITMQ");
        body.put("nota", "La copia en Solicitudes es asíncrona; puede tardar unos segundos.");
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @PutMapping("/v1/catalogo/categorias/{id}")
    public CategoriaV1 actualizar(@PathVariable Long id, @Valid @RequestBody CategoriaRequest req) {
        return CategoriaV1.de(service.actualizarCategoria(id, req.nombre(), req.descripcion()));
    }

    @DeleteMapping("/v1/catalogo/categorias/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        service.desactivarCategoria(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/v1/catalogo/prioridades")
    public List<PrioridadDto> prioridades() {
        return service.listarPrioridades().stream().map(PrioridadDto::de).toList();
    }

    /** Operación de negocio que origina el evento Kafka del tópico 3. */
    @PatchMapping("/v1/catalogo/prioridades/{id}/nombre")
    public ResponseEntity<Map<String, Object>> renombrar(@PathVariable Long id, @Valid @RequestBody PrioridadNombreRequest req) {
        CatalogoFacade.PrioridadRenombrada r = facade.renombrarPrioridad(id, req.nombre());
        Map<String, Object> body = new LinkedHashMap<>();
        if (r.prioridad() == null) {
            body.put("mensaje", "El nombre es idéntico al actual; no se generó evento");
            return ResponseEntity.ok(body);
        }
        body.put("prioridad", PrioridadDto.de(r.prioridad()));
        body.put("nombreAnterior", r.nombreAnterior());
        body.put("eventId", r.eventId());
        body.put("kafka", Map.of("particion", r.particion(), "offset", r.offset()));
        return ResponseEntity.ok(body);
    }

    // ------------------------- v2 -------------------------

    @GetMapping("/v2/catalogo/categorias")
    public Map<String, Object> listarV2() {
        List<CategoriaV2> items = service.listarCategorias().stream().map(CategoriaV2::de).toList();
        return Map.of("version", "v2", "total", items.size(), "items", items);
    }

    @GetMapping("/v2/catalogo/prioridades")
    public Map<String, Object> prioridadesV2() {
        List<PrioridadDto> items = service.listarPrioridades().stream().map(PrioridadDto::de).toList();
        return Map.of("version", "v2", "total", items.size(), "items", items);
    }
}
