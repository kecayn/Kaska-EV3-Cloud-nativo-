package cl.mesatech.solicitudes.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** Resultado del tópico 2: historial de seguimiento con estado anterior y nuevo. */
@Entity
@Table(name = "seguimiento_solicitud")
public class SeguimientoSolicitud {

    public enum Resultado { SALIDA_ATENCION, CONTINUA_SEGUIMIENTO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "solicitud_id", nullable = false)
    private Long solicitudId;

    @Column(name = "event_id", nullable = false, length = 36, unique = true)
    private String eventId;

    @Column(name = "estado_anterior", nullable = false, length = 20)
    private String estadoAnterior;

    @Column(name = "estado_nuevo", nullable = false, length = 20)
    private String estadoNuevo;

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

    protected SeguimientoSolicitud() { }

    public SeguimientoSolicitud(Long solicitudId, String eventId, String estadoAnterior, String estadoNuevo,
                                Resultado resultado, Instant fechaEvento, Integer particion, Long offsetKafka) {
        this.solicitudId = solicitudId;
        this.eventId = eventId;
        this.estadoAnterior = estadoAnterior;
        this.estadoNuevo = estadoNuevo;
        this.resultado = resultado;
        this.fechaEvento = fechaEvento;
        this.fechaRegistro = Instant.now();
        this.particion = particion;
        this.offsetKafka = offsetKafka;
    }

    public Long getId() { return id; }
    public Long getSolicitudId() { return solicitudId; }
    public String getEventId() { return eventId; }
    public String getEstadoAnterior() { return estadoAnterior; }
    public String getEstadoNuevo() { return estadoNuevo; }
    public Resultado getResultado() { return resultado; }
    public Instant getFechaEvento() { return fechaEvento; }
    public Instant getFechaRegistro() { return fechaRegistro; }
    public Integer getParticion() { return particion; }
    public Long getOffsetKafka() { return offsetKafka; }
}
