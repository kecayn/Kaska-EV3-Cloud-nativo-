package cl.mesatech.solicitudes.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AtencionSolicitudRepository extends JpaRepository<AtencionSolicitud, Long> {
    Optional<AtencionSolicitud> findFirstBySolicitudIdOrderByIdDesc(Long solicitudId);
    List<AtencionSolicitud> findByTipoAtencionOrderByIdDesc(AtencionSolicitud.TipoAtencion tipo);
}
