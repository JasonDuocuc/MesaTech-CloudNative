package cl.mesatech.catalogo_service.kafka;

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
    public KafkaListeners(Validator validator, ResultadoKafkaService service, OperacionLog log) {
        this.validator=validator; this.service=service; this.log=log;
    }
    @KafkaListener(id="prioridades", topics=Topicos.PRIORIDADES, groupId=Topicos.GRUPO_PRIORIDADES, concurrency="${KAFKA_CONCURRENCY_PRIORIDADES:3}")
    public void prioridades(ConsumerRecord<String, PrioridadModificada> record) {
        recibir(record, Topicos.GRUPO_PRIORIDADES);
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
        if (e instanceof PrioridadModificada p && p.nombreAnterior().equals(p.nombreNuevo())) { log.consumo(record,grupo,"RECHAZADO","nombreNuevo:sin_cambio"); return; }
        String decision=service.procesar(record,grupo);
        log.consumo(record,grupo,decision.equals("DUPLICADO") ? "DUPLICADO" : "GUARDADO",decision);
    }
}
