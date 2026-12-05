package cl.mesatech.solicitudes_service.kafka;

import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import tools.jackson.databind.json.JsonMapper;

@Service
public class KafkaOutbox {
    private final KafkaPendienteRepository repo;
    private final JsonMapper mapper;
    private final KafkaTemplate<String, String> kafka;
    private final OperacionLog log;
    public KafkaOutbox(KafkaPendienteRepository repo, JsonMapper mapper, KafkaTemplate<String, String> kafka, OperacionLog log) {
        this.repo=repo; this.mapper=mapper; this.kafka=kafka; this.log=log;
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void registrar(String topico, EventoKafka evento) {
        repo.save(new KafkaPendiente(evento.eventId(), topico, evento.entidadId().toString(), mapper.writeValueAsString(evento)));
    }
    @Scheduled(fixedDelayString="${mesatech.kafka.outbox-ms:1000}")
    public void publicar() {
        for (KafkaPendiente e : repo.findTop100ByPublicadoFalseOrderBySecuenciaAsc()) {
            try {
                var m = kafka.send(e.getTopico(), e.getClave(), e.getPayload()).get(20, TimeUnit.SECONDS).getRecordMetadata();
                log.envio(e.getTopico(), e.getClave(), e.getEventId(), m.partition(), m.offset(), true);
                e.marcarPublicado();
                repo.save(e);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.envio(e.getTopico(), e.getClave(), e.getEventId(), -1, -1, false);
                return;
            }
        }
    }
}
