package cl.mesatech.solicitudes.service;

import cl.mesatech.solicitudes.domain.RevisionPrioridad;

import java.util.Locale;

/**
 * Regla del tópico 3.
 * Se normalizan ambos nombres: trim + colapsar espacios internos + minúsculas (Locale raíz).
 *  - Si los normalizados son iguales => la diferencia era SOLO de mayúsculas/espacios => CORRECCION_FORMATO.
 *  - Si difieren (otra palabra, letra, tilde, etc.) => REQUIERE_REVISION.
 * Ejemplos: "Alta" -> "  ALTA " = CORRECCION_FORMATO; "Alta" -> "Crítica" = REQUIERE_REVISION;
 *           "Media" -> "Média" = REQUIERE_REVISION (la tilde cambia el texto, no es solo formato).
 */
public final class ReglaNombrePrioridad {

    private ReglaNombrePrioridad() { }

    public static String normalizar(String s) {
        return s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public static RevisionPrioridad.Resultado clasificar(String anterior, String nuevo) {
        return normalizar(anterior).equals(normalizar(nuevo))
                ? RevisionPrioridad.Resultado.CORRECCION_FORMATO
                : RevisionPrioridad.Resultado.REQUIERE_REVISION;
    }
}
