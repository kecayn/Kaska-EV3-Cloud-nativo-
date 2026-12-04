package cl.mesatech.solicitudes.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** Copia local de prioridades (sembrada por SQL, nombre actualizado por el tópico Kafka 3). */
@Entity
@Table(name = "prioridad_local")
public class PrioridadLocal {

    @Id
    @Column(name = "prioridad_id")
    private Long prioridadId;

    @Column(name = "codigo", nullable = false, length = 10)
    private String codigo;

    @Column(name = "nombre", nullable = false, length = 50)
    private String nombre;

    @Column(name = "fecha_actualizacion", nullable = false)
    private Instant fechaActualizacion;

    protected PrioridadLocal() { }

    public PrioridadLocal(Long prioridadId, String codigo, String nombre) {
        this.prioridadId = prioridadId;
        this.codigo = codigo;
        this.nombre = nombre;
        this.fechaActualizacion = Instant.now();
    }

    public void renombrar(String nombre) {
        this.nombre = nombre;
        this.fechaActualizacion = Instant.now();
    }

    public Long getPrioridadId() { return prioridadId; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public Instant getFechaActualizacion() { return fechaActualizacion; }
}
