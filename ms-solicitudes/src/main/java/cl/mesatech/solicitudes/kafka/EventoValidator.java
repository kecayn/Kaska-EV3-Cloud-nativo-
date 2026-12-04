package cl.mesatech.solicitudes.kafka;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.hibernate.validator.HibernateValidator;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Valida el DTO recibido por el listener ANTES de aplicar la regla de negocio.
 * Tolerancia de reloj de 5 min para @PastOrPresent (EC2 distintas pueden tener pequeñas diferencias).
 */
@Component
public class EventoValidator {

    public record Violacion(String campo, String motivo) { }

    private final Validator validator = Validation.byProvider(HibernateValidator.class)
            .configure()
            .temporalValidationTolerance(Duration.ofMinutes(5))
            .buildValidatorFactory()
            .getValidator();

    public List<Violacion> validar(Object dto, String key, String keyEsperada) {
        List<Violacion> out = new ArrayList<>();
        if (dto == null) {
            out.add(new Violacion("payload", "vacío"));
            return out;
        }
        for (ConstraintViolation<Object> v : validator.validate(dto)) {
            String campo = v.getPropertyPath().toString();
            if ("transicionPermitida".equals(campo)) {
                campo = "estadoAnterior->estadoNuevo";
            }
            out.add(new Violacion(campo, v.getMessage()));
        }
        // La key debe coincidir con el ID de la entidad del payload (afinidad de partición).
        if (keyEsperada != null && key != null && !key.equals(keyEsperada)) {
            out.add(new Violacion("key", "no coincide con el ID de la entidad (" + keyEsperada + ")"));
        }
        out.sort(Comparator.comparing(Violacion::campo));
        return out;
    }
}
