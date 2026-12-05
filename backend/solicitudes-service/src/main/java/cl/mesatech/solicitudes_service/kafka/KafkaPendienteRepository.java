package cl.mesatech.solicitudes_service.kafka;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KafkaPendienteRepository extends JpaRepository<KafkaPendiente, Long> {
    List<KafkaPendiente> findTop100ByPublicadoFalseOrderBySecuenciaAsc();
}
