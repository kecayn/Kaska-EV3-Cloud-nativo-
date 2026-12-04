package cl.mesatech.solicitudes.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** Copia local (RDS Solicitudes) de la categoría recibida por RabbitMQ. PK = categoriaId ORIGINAL de Catálogo. */
@Entity
@Table(name = "categoria_local")
public class CategoriaLocal {

    @Id
    @Column(name = "categoria_id")
    private Long categoriaId;

    @Column(name = "nombre", nullable = false, length = 80)
    private String nombre;

    @Column(name = "event_id", nullable = false, length = 36)
    private String eventId;

    @Column(name = "fecha_evento", nullable = false)
    private Instant fechaEvento;

    @Column(name = "fecha_recepcion", nullable = false)
    private Instant fechaRecepcion;

    protected CategoriaLocal() { }

    public CategoriaLocal(Long categoriaId, String nombre, String eventId, Instant fechaEvento) {
        this.categoriaId = categoriaId;
        this.nombre = nombre;
        this.eventId = eventId;
        this.fechaEvento = fechaEvento;
        this.fechaRecepcion = Instant.now();
    }

    public Long getCategoriaId() { return categoriaId; }
    public String getNombre() { return nombre; }
    public String getEventId() { return eventId; }
    public Instant getFechaEvento() { return fechaEvento; }
    public Instant getFechaRecepcion() { return fechaRecepcion; }
}
