package cl.mesatech.solicitudes.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Flujo EP1: CREADA -> ASIGNADA -> EN_PROCESO -> RESUELTA -> CERRADA, con CANCELADA permitida
 * antes de resolver. Regla mínima: no se puede pasar a RESUELTA si no está EN_PROCESO.
 */
public enum EstadoSolicitud {
    CREADA, ASIGNADA, EN_PROCESO, RESUELTA, CERRADA, CANCELADA;

    public Set<EstadoSolicitud> siguientesPermitidos() {
        return switch (this) {
            case CREADA -> EnumSet.of(ASIGNADA, CANCELADA);
            case ASIGNADA -> EnumSet.of(EN_PROCESO, CANCELADA);
            case EN_PROCESO -> EnumSet.of(RESUELTA, CANCELADA);
            case RESUELTA -> EnumSet.of(CERRADA, EN_PROCESO); // reapertura si la solución no sirvió
            case CERRADA, CANCELADA -> EnumSet.noneOf(EstadoSolicitud.class);
        };
    }

    public boolean puedePasarA(EstadoSolicitud nuevo) {
        return siguientesPermitidos().contains(nuevo);
    }
}
