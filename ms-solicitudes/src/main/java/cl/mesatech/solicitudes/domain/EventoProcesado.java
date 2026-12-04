package cl.mesatech.solicitudes.domain;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Registro de eventos Kafka procesados con éxito (se escribe en la MISMA transacción que el resultado
 * de negocio). Permite: (a) descartar re-entregas del mismo eventId, (b) buscar un eventId en RDS.
 * Los eventos rechazados NO se guardan aquí (no hay escritura de negocio para datos inválidos).
 */
@Entity
@Table(name = "evento_procesado")
public class EventoProcesado {

    @Id
    @Column(name = "event_id", length = 36)
    private String eventId;

    @Column(name = "topico", nullable = false, length = 80)
    private String topico;

    @Column(name = "particion", nullable = false)
    private Integer particion;

    @Column(name = "offset_kafka", nullable = false)
    private Long offsetKafka;

    @Column(name = "clave", nullable = false, length = 40)
    private String clave;

    @Column(name = "resultado", nullable = false, length = 30)
    private String resultado;

    @Column(name = "fecha_proceso", nullable = false)
    private Instant fechaProceso;

    protected EventoProcesado() { }

    public EventoProcesado(String eventId, String topico, Integer particion, Long offsetKafka, String clave, String resultado) {
        this.eventId = eventId;
        this.topico = topico;
        this.particion = particion;
        this.offsetKafka = offsetKafka;
        this.clave = clave;
        this.resultado = resultado;
        this.fechaProceso = Instant.now();
    }

    public String getEventId() { return eventId; }
    public String getTopico() { return topico; }
    public Integer getParticion() { return particion; }
    public Long getOffsetKafka() { return offsetKafka; }
    public String getClave() { return clave; }
    public String getResultado() { return resultado; }
    public Instant getFechaProceso() { return fechaProceso; }
}
