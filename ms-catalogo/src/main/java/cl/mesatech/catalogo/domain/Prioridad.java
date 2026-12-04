package cl.mesatech.catalogo.domain;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Prioridad del catálogo. El "codigo" (ALTA, MEDIA, BAJA) es estable y lo usa la regla de atención
 * preferente; el "nombre" es el texto visible que el administrador puede renombrar (tópico Kafka 3).
 */
@Entity
@Table(name = "prioridad")
public class Prioridad {

    @Id
    @Column(name = "id")
    private Long id;

    @Column(name = "codigo", nullable = false, length = 10, unique = true)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 50)
    private String nombre;

    @Column(name = "nivel", nullable = false)
    private int nivel;

    @Column(name = "fecha_actualizacion", nullable = false)
    private Instant fechaActualizacion;

    protected Prioridad() { }

    public void renombrar(String nuevoNombre) {
        this.nombre = nuevoNombre;
        this.fechaActualizacion = Instant.now();
    }

    public Long getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public int getNivel() { return nivel; }
    public Instant getFechaActualizacion() { return fechaActualizacion; }
}
