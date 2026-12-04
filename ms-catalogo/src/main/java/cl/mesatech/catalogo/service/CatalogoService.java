package cl.mesatech.catalogo.service;

import cl.mesatech.catalogo.domain.Categoria;
import cl.mesatech.catalogo.domain.CategoriaRepository;
import cl.mesatech.catalogo.domain.Prioridad;
import cl.mesatech.catalogo.domain.PrioridadRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Operaciones de negocio sobre RDS Catálogo. Cada método es una transacción corta:
 * la publicación del evento ocurre DESPUÉS del commit (en CatalogoFacade), para no publicar
 * eventos de datos que luego se revierten.
 */
@Service
public class CatalogoService {

    private final CategoriaRepository categorias;
    private final PrioridadRepository prioridades;

    public CatalogoService(CategoriaRepository categorias, PrioridadRepository prioridades) {
        this.categorias = categorias;
        this.prioridades = prioridades;
    }

    @Transactional(readOnly = true)
    public List<Categoria> listarCategorias() {
        return categorias.findByActivaTrueOrderByIdAsc();
    }

    @Transactional
    public Categoria crearCategoria(String nombre, String descripcion) {
        String limpio = nombre.trim();
        if (categorias.existsByNombreIgnoreCase(limpio)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una categoría con ese nombre");
        }
        return categorias.save(new Categoria(limpio, descripcion));
    }

    @Transactional
    public Categoria actualizarCategoria(Long id, String nombre, String descripcion) {
        Categoria c = categorias.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada"));
        c.actualizar(nombre.trim(), descripcion);
        return c;
    }

    @Transactional
    public void desactivarCategoria(Long id) {
        Categoria c = categorias.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada"));
        c.desactivar();
    }

    @Transactional(readOnly = true)
    public List<Prioridad> listarPrioridades() {
        return prioridades.findAllByOrderByNivelAsc();
    }

    /** Resultado del renombre: nombre anterior y prioridad actualizada (null si no hubo cambio). */
    public record Renombre(String nombreAnterior, Prioridad prioridad) { }

    @Transactional
    public Renombre renombrarPrioridad(Long id, String nuevoNombre) {
        Prioridad p = prioridades.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Prioridad no encontrada"));
        String anterior = p.getNombre();
        if (anterior.equals(nuevoNombre)) {
            return new Renombre(anterior, null); // idéntico: no es una operación, no genera evento
        }
        // Se guarda el texto tal como lo envió el administrador (sin trim) para que el consumidor
        // pueda distinguir corrección de formato (mayúsculas/espacios) de cambio real.
        p.renombrar(nuevoNombre);
        return new Renombre(anterior, p);
    }
}
