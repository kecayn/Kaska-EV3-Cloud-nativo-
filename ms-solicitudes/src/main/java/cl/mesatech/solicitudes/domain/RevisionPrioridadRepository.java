package cl.mesatech.solicitudes.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RevisionPrioridadRepository extends JpaRepository<RevisionPrioridad, Long> {
    List<RevisionPrioridad> findAllByOrderByIdDesc();
}
