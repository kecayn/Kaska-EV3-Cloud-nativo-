package cl.mesatech.solicitudes.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** Resultado del tópico 3: REQUIERE_REVISION (cambio real) o CORRECCION_FORMATO (solo mayúsculas/espacios). */
@Entity
@Table(name = "revision_prioridad")
public class RevisionPrioridad {

    public enum Resultado { REQUIERE_REVISION, CORRECCION_FORMATO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "prioridad_id", nullable = false)
    private Long prioridadId;

    @Column(name = "event_id", nullable = false, length = 36, unique = true)
    private String eventId;

    @Column(name = "nombre_anterior", nullable = false, length = 50)
    private String nombreAnterior;

    @Column(name = "nombre_nuevo", nullable = false, length = 50)
    private String nombreNuevo;

    @Enumerated(EnumType.STRING)
    @Column(name = "resultado", nullable = false, length = 25)
    private Resultado resultado;

    @Column(name = "fecha_evento", nullable = false)
    private Instant fechaEvento;

    @Column(name = "fecha_registro", nullable = false)
    private Instant fechaRegistro;

    @Column(name = "particion", nullable = false)
    private Integer particion;

    @Column(name = "offset_kafka", nullable = false)
    private Long offsetKafka;

    protected RevisionPrioridad() { }

    public RevisionPrioridad(Long prioridadId, String eventId, String nombreAnterior, String nombreNuevo,
                             Resultado resultado, Instant fechaEvento, Integer particion, Long offsetKafka) {
        this.prioridadId = prioridadId;
        this.eventId = eventId;
        this.nombreAnterior = nombreAnterior;
        this.nombreNuevo = nombreNuevo;
        this.resultado = resultado;
        this.fechaEvento = fechaEvento;
        this.fechaRegistro = Instant.now();
        this.particion = particion;
        this.offsetKafka = offsetKafka;
    }

    public Long getId() { return id; }
    public Long getPrioridadId() { return prioridadId; }
    public String getEventId() { return eventId; }
    public String getNombreAnterior() { return nombreAnterior; }
    public String getNombreNuevo() { return nombreNuevo; }
    public Resultado getResultado() { return resultado; }
    public Instant getFechaEvento() { return fechaEvento; }
    public Instant getFechaRegistro() { return fechaRegistro; }
    public Integer getParticion() { return particion; }
    public Long getOffsetKafka() { return offsetKafka; }
}
