package cl.mesatech.solicitudes.service;

import cl.mesatech.solicitudes.domain.*;
import cl.mesatech.solicitudes.event.PrioridadNombreCambiadoEvent;
import cl.mesatech.solicitudes.event.SolicitudCreadaEvent;
import cl.mesatech.solicitudes.event.SolicitudEstadoCambiadoEvent;
import cl.mesatech.solicitudes.kafka.ContextoKafka;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reglas de negocio de los 3 tópicos. Cada método:
 *  1) descarta re-entregas (eventId ya procesado => DUPLICADO, sin escribir),
 *  2) aplica la regla,
 *  3) guarda resultado + evento_procesado en UNA transacción de RDS Solicitudes.
 * Devuelve la decisión, que el listener registra en el log DESPUÉS del commit.
 */
@Service
public class ProcesamientoEventosService {

    public static final String DUPLICADO = "DUPLICADO";

    private final AtencionSolicitudRepository atenciones;
    private final SeguimientoSolicitudRepository seguimientos;
    private final RevisionPrioridadRepository revisiones;
    private final PrioridadLocalRepository prioridades;
    private final EventoProcesadoRepository procesados;

    public ProcesamientoEventosService(AtencionSolicitudRepository atenciones,
                                       SeguimientoSolicitudRepository seguimientos,
                                       RevisionPrioridadRepository revisiones,
                                       PrioridadLocalRepository prioridades,
                                       EventoProcesadoRepository procesados) {
        this.atenciones = atenciones;
        this.seguimientos = seguimientos;
        this.revisiones = revisiones;
        this.prioridades = prioridades;
        this.procesados = procesados;
    }

    /** Tópico 1: prioridad ALTA => PREFERENTE; MEDIA/BAJA => NORMAL. */
    @Transactional
    public String procesarCreacion(SolicitudCreadaEvent e, ContextoKafka ctx) {
        if (procesados.existsById(e.eventId())) {
            return DUPLICADO;
        }
        AtencionSolicitud.TipoAtencion tipo = "ALTA".equals(e.prioridadCodigo())
                ? AtencionSolicitud.TipoAtencion.PREFERENTE
                : AtencionSolicitud.TipoAtencion.NORMAL;
        atenciones.save(new AtencionSolicitud(e.solicitudId(), e.eventId(), e.prioridadCodigo(), tipo,
                e.fechaEvento(), ctx.particion(), ctx.offset()));
        String decision = "ATENCION_" + tipo.name();
        procesados.save(new EventoProcesado(e.eventId(), ctx.topico(), ctx.particion(), ctx.offset(), ctx.key(), decision));
        return decision;
    }

    /** Tópico 2: RESUELTA o CERRADA => SALIDA_ATENCION; cualquier otro cambio válido => CONTINUA_SEGUIMIENTO. */
    @Transactional
    public String procesarCambioEstado(SolicitudEstadoCambiadoEvent e, ContextoKafka ctx) {
        if (procesados.existsById(e.eventId())) {
            return DUPLICADO;
        }
        boolean sale = "RESUELTA".equals(e.estadoNuevo()) || "CERRADA".equals(e.estadoNuevo());
        SeguimientoSolicitud.Resultado r = sale
                ? SeguimientoSolicitud.Resultado.SALIDA_ATENCION
                : SeguimientoSolicitud.Resultado.CONTINUA_SEGUIMIENTO;
        seguimientos.save(new SeguimientoSolicitud(e.solicitudId(), e.eventId(), e.estadoAnterior(), e.estadoNuevo(),
                r, e.fechaEvento(), ctx.particion(), ctx.offset()));
        procesados.save(new EventoProcesado(e.eventId(), ctx.topico(), ctx.particion(), ctx.offset(), ctx.key(), r.name()));
        return r.name();
    }

    /** Tópico 3: cambio real => REQUIERE_REVISION; solo mayúsculas/espacios => CORRECCION_FORMATO. */
    @Transactional
    public String procesarCambioNombrePrioridad(PrioridadNombreCambiadoEvent e, ContextoKafka ctx) {
        if (procesados.existsById(e.eventId())) {
            return DUPLICADO;
        }
        RevisionPrioridad.Resultado r = ReglaNombrePrioridad.clasificar(e.nombreAnterior(), e.nombreNuevo());
        revisiones.save(new RevisionPrioridad(e.prioridadId(), e.eventId(), e.nombreAnterior(), e.nombreNuevo(),
                r, e.fechaEvento(), ctx.particion(), ctx.offset()));
        // Mantiene actualizada la copia local del nombre visible (si la prioridad existe localmente).
        prioridades.findById(e.prioridadId()).ifPresent(p -> p.renombrar(e.nombreNuevo()));
        procesados.save(new EventoProcesado(e.eventId(), ctx.topico(), ctx.particion(), ctx.offset(), ctx.key(), r.name()));
        return r.name();
    }
}
