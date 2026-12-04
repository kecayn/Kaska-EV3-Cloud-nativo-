package cl.mesatech.solicitudes.kafka;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Retardo artificial por evento (KAFKA_DELAY_PROCESAMIENTO_MS). Solo para reproducir el incidente de
 * consumer lag de forma controlada y comparable entre concurrencia 1 y 3. En operación normal = 0.
 */
@Component
public class ProcesamientoSimulado {

    private final long delayMs;

    public ProcesamientoSimulado(@Value("${mesatech.kafka.delay-procesamiento-ms}") long delayMs) {
        this.delayMs = delayMs;
    }

    public void esperar() {
        if (delayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
