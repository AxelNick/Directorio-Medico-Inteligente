package pe.edu.uni.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.uni.backend.entity.ConocimientoTriage;

public interface ConocimientoTriageRepository extends JpaRepository<ConocimientoTriage, Long> {
    boolean existsByTexto(String texto);
}
