package cl.mesatech.solicitudes.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoriaLocalRepository extends JpaRepository<CategoriaLocal, Long> {
    List<CategoriaLocal> findAllByOrderByCategoriaIdAsc();
}
