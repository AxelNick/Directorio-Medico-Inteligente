package pe.edu.uni.backend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.edu.uni.backend.entity.ClaveLlm;

import java.util.List;
import java.util.Optional;

public interface ClaveLlmRepository extends JpaRepository<ClaveLlm, Long> {
    Optional<ClaveLlm> findByHuella(String huella);
    List<ClaveLlm> findAllByOrderByIdAsc();
}
