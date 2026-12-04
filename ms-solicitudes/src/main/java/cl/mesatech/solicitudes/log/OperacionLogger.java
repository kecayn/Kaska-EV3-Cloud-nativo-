package cl.mesatech.solicitudes.log;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Log operativo en formato JSON Lines (logs/operacion.jsonl).
 * Campos fijos: fechaUtc, nivel, servicio, grupo, topico, particion, offset, key, eventId, resultado.
 * NUNCA registrar tokens, contraseñas ni datos personales (nombres, correos, descripciones libres).
 */
@Component
public class OperacionLogger {

    private static final Logger OP = LoggerFactory.getLogger("OPERACION");

    private final ObjectMapper mapper;
    private final String servicio;

    public OperacionLogger(ObjectMapper mapper, @Value("${mesatech.servicio}") String servicio) {
        this.mapper = mapper;
        this.servicio = servicio;
    }

    public Registro registro(String nivel, String resultado) {
        return new Registro(nivel, resultado);
    }

    public final class Registro {
        private final Map<String, Object> campos = new LinkedHashMap<>();

        private Registro(String nivel, String resultado) {
            campos.put("fechaUtc", Instant.now().truncatedTo(ChronoUnit.MILLIS).toString());
            campos.put("nivel", nivel);
            campos.put("servicio", servicio);
            campos.put("grupo", null);
            campos.put("topico", null);
            campos.put("particion", null);
            campos.put("offset", null);
            campos.put("key", null);
            campos.put("eventId", null);
            campos.put("resultado", resultado);
        }

        public Registro grupo(String v) { campos.put("grupo", v); return this; }
        public Registro topico(String v) { campos.put("topico", v); return this; }
        public Registro particion(Integer v) { campos.put("particion", v); return this; }
        public Registro offset(Long v) { campos.put("offset", v); return this; }
        public Registro key(String v) { campos.put("key", v); return this; }
        public Registro eventId(String v) { campos.put("eventId", v); return this; }
        public Registro dato(String nombre, Object v) { campos.put(nombre, v); return this; }

        public void log() {
            String linea;
            try {
                linea = mapper.writeValueAsString(campos);
            } catch (JsonProcessingException e) {
                linea = campos.toString();
            }
            switch (String.valueOf(campos.get("nivel"))) {
                case "ERROR" -> OP.error(linea);
                case "WARN" -> OP.warn(linea);
                default -> OP.info(linea);
            }
        }
    }
}
