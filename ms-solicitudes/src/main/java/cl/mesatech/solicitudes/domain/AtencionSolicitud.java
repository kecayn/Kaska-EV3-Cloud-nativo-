package cl.mesatech.solicitudes.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** Resultado del tópico 1: atención PREFERENTE (prioridad ALTA) o NORMAL. */
@Entity
@Table(name = "atencion_solicitud")
public class AtencionSolicitud {

    public enum TipoAtencion { PREFERENTE, NORMAL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "solicitud_id", nullable = false)
    private Long solicitudId;

    @Column(name = "event_id", nullable = false, length = 36, unique = true)
    private String eventId;

    @Column(name = "prioridad_codigo", nullable = false, length = 10)
    private String prioridadCodigo;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_atencion", nullable = false, length = 12)
    private TipoAtencion tipoAtencion;

    @Column(name = "fecha_evento", nullable = false)
    private Instant fechaEvento;

    @Column(name = "fecha_registro", nullable = false)
    private Instant fechaRegistro;

    @Column(name = "particion", nullable = false)
    private Integer particion;

    @Column(name = "offset_kafka", nullable = false)
    private Long offsetKafka;

    protected AtencionSolicitud() { }

    public AtencionSolicitud(Long solicitudId, String eventId, String prioridadCodigo, TipoAtencion tipoAtencion,
                             Instant fechaEvento, Integer particion, Long offsetKafka) {
        this.solicitudId = solicitudId;
        this.eventId = eventId;
        this.prioridadCodigo = prioridadCodigo;
        this.tipoAtencion = tipoAtencion;
        this.fechaEvento = fechaEvento;
        this.fechaRegistro = Instant.now();
        this.particion = particion;
        this.offsetKafka = offsetKafka;
    }

    public Long getId() { return id; }
    public Long getSolicitudId() { return solicitudId; }
    public String getEventId() { return eventId; }
    public String getPrioridadCodigo() { return prioridadCodigo; }
    public TipoAtencion getTipoAtencion() { return tipoAtencion; }
    public Instant getFechaEvento() { return fechaEvento; }
    public Instant getFechaRegistro() { return fechaRegistro; }
    public Integer getParticion() { return particion; }
    public Long getOffsetKafka() { return offsetKafka; }
}
