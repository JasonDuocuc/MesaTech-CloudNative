package cl.mesatech.catalogo_service.kafka;

import org.apache.kafka.common.serialization.Deserializer;
import tools.jackson.databind.json.JsonMapper;

public class EventoDeserializer implements Deserializer<EventoKafka> {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Override
    public EventoKafka deserialize(String topic, byte[] data) {
        if (data == null) return null;
        try {
            return switch (topic) {
                case Topicos.PRIORIDADES -> mapper.readValue(data, PrioridadModificada.class);
                default -> null;
            };
        } catch (RuntimeException e) {
            return null;
        }
    }
}
