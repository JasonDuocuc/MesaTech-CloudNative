package cl.mesatech.solicitudes_service.kafka;

import java.time.Instant;

public interface EventoKafka {
    String eventId();
    Long entidadId();
    Instant fechaEvento();
    String tipoEvento();
}
