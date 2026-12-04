package cl.mesatech.solicitudes.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "solicitud")
public class Solicitud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "titulo", nullable = false, length = 120)
    private String titulo;

    @Column(name = "descripcion", nullable = false, length = 2000)
    private String descripcion;

    @Column(name = "categoria_id", nullable = false)
    private Long categoriaId;

    @Column(name = "prioridad_codigo", nullable = false, length = 10)
    private String prioridadCodigo;

    /** oid del usuario en Entra ID (identificador seudónimo). No se escribe en los logs. */
    @Column(name = "solicitante_id", nullable = false, length = 64)
    private String solicitanteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    private EstadoSolicitud estado;

    @Column(name = "fecha_creacion", nullable = false)
    private Instant fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private Instant fechaActualizacion;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Solicitud() { }

    public Solicitud(String titulo, String descripcion, Long categoriaId, String prioridadCodigo, String solicitanteId) {
        this.titulo = titulo;
        this.descripcion = descripcion;
        this.categoriaId = categoriaId;
        this.prioridadCodigo = prioridadCodigo;
        this.solicitanteId = solicitanteId;
        this.estado = EstadoSolicitud.CREADA;
        this.fechaCreacion = Instant.now();
        this.fechaActualizacion = this.fechaCreacion;
    }

    public void cambiarEstado(EstadoSolicitud nuevo) {
        this.estado = nuevo;
        this.fechaActualizacion = Instant.now();
    }

    public Long getId() { return id; }
    public String getTitulo() { return titulo; }
    public String getDescripcion() { return descripcion; }
    public Long getCategoriaId() { return categoriaId; }
    public String getPrioridadCodigo() { return prioridadCodigo; }
    public String getSolicitanteId() { return solicitanteId; }
    public EstadoSolicitud getEstado() { return estado; }
    public Instant getFechaCreacion() { return fechaCreacion; }
    public Instant getFechaActualizacion() { return fechaActualizacion; }
    public Long getVersion() { return version; }
}
