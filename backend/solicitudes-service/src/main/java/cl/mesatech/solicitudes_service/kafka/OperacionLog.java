package cl.mesatech.solicitudes_service.kafka;

import java.time.Instant;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class OperacionLog {
    private static final Logger LOG = LoggerFactory.getLogger("mesatech.operacion");
    public static final String SERVICIO = "solicitudes-service";
    public static String seguro(Object value) {
        if (value == null) return "-";
        String s = value.toString();
        return s.matches("[A-Za-z0-9_.:-]{1,100}") ? s : "-";
    }
    public static String keySegura(Object value) {
        return value instanceof String s && s.matches("[0-9]{1,19}") ? s : "-";
    }
    public static String idSeguro(Object value) {
        return value instanceof String s && s.matches("[0-9a-fA-F-]{36}") ? s : "-";
    }
    public void consumo(ConsumerRecord<?, ?> r, String grupo, String resultado, String detalle) {
        String id = r.value() instanceof EventoKafka e ? idSeguro(e.eventId()) : "-";
        String mensaje = "utc={} nivel={} servicio={} grupo={} topico={} particion={} offset={} key={} eventId={} resultado={} detalle={}";
        Object[] args = {Instant.now(), resultado.equals("RECHAZADO") || resultado.equals("REINTENTOS_AGOTADOS") ? "WARN" : "INFO", SERVICIO, grupo, r.topic(), r.partition(), r.offset(), keySegura(r.key()), id, resultado, detalle};
        if (resultado.equals("RECHAZADO") || resultado.equals("REINTENTOS_AGOTADOS")) LOG.warn(mensaje, args);
        else LOG.info(mensaje, args);
    }
    public void agotado(ConsumerRecord<?, ?> r, Exception ex) {
        consumo(r, grupo(r.topic()), "REINTENTOS_AGOTADOS", ex.getClass().getSimpleName());
    }
    private String grupo(String topic) {
        return switch (topic) {
            case Topicos.CREADAS -> Topicos.GRUPO_CREADAS;
            case Topicos.ESTADOS -> Topicos.GRUPO_ESTADOS;
            default -> "-";
        };
    }
    public void envio(String topic, String key, String id, int partition, long offset, boolean ok) {
        String mensaje = "utc={} nivel={} servicio={} grupo=- topico={} particion={} offset={} key={} eventId={} resultado={}";
        Object[] args = {Instant.now(), ok ? "INFO" : "WARN", SERVICIO, topic, partition, offset, keySegura(key), idSeguro(id), ok ? "ENVIO_CONFIRMADO" : "ENVIO_FALLIDO"};
        if (ok) LOG.info(mensaje, args); else LOG.warn(mensaje, args);
    }
}
