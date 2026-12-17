package pe.edu.uni.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.uni.backend.entity.UsoLlm;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface UsoLlmRepository extends JpaRepository<UsoLlm, Long> {
    Optional<UsoLlm> findByFechaAndHuella(LocalDate fecha, String huella);
    List<UsoLlm> findByFecha(LocalDate fecha);
}
