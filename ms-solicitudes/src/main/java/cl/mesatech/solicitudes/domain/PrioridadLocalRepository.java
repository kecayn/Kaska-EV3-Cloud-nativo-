package cl.mesatech.solicitudes.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PrioridadLocalRepository extends JpaRepository<PrioridadLocal, Long> {
    Optional<PrioridadLocal> findByCodigo(String codigo);
}
