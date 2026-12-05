package cl.mesatech.solicitudes_service.kafka;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResultadoKafkaService {
    private final ResultadoKafkaRepository repo;
    public ResultadoKafkaService(ResultadoKafkaRepository repo) { this.repo=repo; }
    @Transactional
    public String procesar(ConsumerRecord<String, ? extends EventoKafka> r, String grupo) {
        EventoKafka e=r.value();
        if (repo.existsById(e.eventId())) return "DUPLICADO";
        String decision;
        String anterior=null;
        String nuevo;
        if (e instanceof SolicitudCreada c) {
            nuevo=c.prioridadNombre(); decision=ReglasKafka.creacion(nuevo);
        } else if (e instanceof SolicitudEstado s) {
            anterior=s.estadoAnterior(); nuevo=s.estadoNuevo(); decision=ReglasKafka.estado(nuevo);
        } else throw new IllegalArgumentException("Tipo no soportado");
        repo.saveAndFlush(new ResultadoKafka(e,r.topic(),grupo,r.partition(),r.offset(),r.key(),decision,anterior,nuevo));
        return decision;
    }
}
