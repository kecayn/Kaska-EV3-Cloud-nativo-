package cl.mesatech.solicitudes.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SolicitudRepository extends JpaRepository<Solicitud, Long> {
    List<Solicitud> findBySolicitanteIdOrderByIdDesc(String solicitanteId);
    List<Solicitud> findAllByOrderByIdDesc();
}
