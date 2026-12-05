package cl.mesatech.solicitudes_service.kafka;

import jakarta.validation.Validator;
import java.util.stream.Collectors;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class KafkaListeners {
    private final Validator validator;
    private final ResultadoKafkaService service;
    private final OperacionLog log;
    private final java.util.concurrent.atomic.AtomicInteger demora = new java.util.concurrent.atomic.AtomicInteger();
    public void demora(int ms) { demora.set(ms); }
    public KafkaListeners(Validator validator, ResultadoKafkaService service, OperacionLog log) {
        this.validator=validator; this.service=service; this.log=log;
    }
    @KafkaListener(id="creadas", topics=Topicos.CREADAS, groupId=Topicos.GRUPO_CREADAS, concurrency="${KAFKA_CONCURRENCY_CREADAS:3}")
    public void creadas(ConsumerRecord<String, SolicitudCreada> record) {
        int ms=demora.get();
        if (ms>0) {
            try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("Interrumpido", e); }
        }
        recibir(record, Topicos.GRUPO_CREADAS);
    }
    @KafkaListener(id="estados", topics=Topicos.ESTADOS, groupId=Topicos.GRUPO_ESTADOS, concurrency="${KAFKA_CONCURRENCY_ESTADOS:3}")
    public void estados(ConsumerRecord<String, SolicitudEstado> record) {
        recibir(record, Topicos.GRUPO_ESTADOS);
    }
    private void recibir(ConsumerRecord<String, ? extends EventoKafka> record, String grupo) {
        EventoKafka e=record.value();
        if (e==null) { log.consumo(record,grupo,"RECHAZADO","payload:JSON_o_tipo_invalido"); return; }
        var errores=validator.validate(e);
        if (!errores.isEmpty()) {
            String detalle=errores.stream().map(v -> v.getPropertyPath()+":"+v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName()).sorted().collect(Collectors.joining(","));
            log.consumo(record,grupo,"RECHAZADO",detalle); return;
        }
        if (!e.entidadId().toString().equals(record.key())) { log.consumo(record,grupo,"RECHAZADO","key:no_coincide_con_entidad"); return; }
        if (e instanceof SolicitudEstado s && !ReglasKafka.transicion(s.estadoAnterior(),s.estadoNuevo())) { log.consumo(record,grupo,"RECHAZADO","estadoNuevo:transicion_invalida"); return; }
        String decision=service.procesar(record,grupo);
        log.consumo(record,grupo,decision.equals("DUPLICADO") ? "DUPLICADO" : "GUARDADO",decision);
    }
}
