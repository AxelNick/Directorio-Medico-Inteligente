package pe.edu.uni.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.uni.backend.entity.TerminoTriage;

import java.util.List;

public interface TerminoTriageRepository extends JpaRepository<TerminoTriage, Long> {
    boolean existsByTipoAndNormalizado(TerminoTriage.Tipo tipo, String normalizado);
    List<TerminoTriage> findAllByOrderByTipoAscTemaAscIdiomaAscTerminoAsc();
}
