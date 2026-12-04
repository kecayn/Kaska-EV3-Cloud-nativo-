package cl.mesatech.solicitudes.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SeguimientoSolicitudRepository extends JpaRepository<SeguimientoSolicitud, Long> {
    List<SeguimientoSolicitud> findBySolicitudIdOrderByIdAsc(Long solicitudId);
    Optional<SeguimientoSolicitud> findFirstBySolicitudIdOrderByIdDesc(Long solicitudId);
}
