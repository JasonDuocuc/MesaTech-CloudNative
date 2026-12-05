package cl.mesatech.solicitudes_service.kafka;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ResultadoKafkaRepository extends JpaRepository<ResultadoKafka, String> {
    java.util.List<ResultadoKafka> findTop100ByOrderByFechaProcesadoDesc();
}
