package cl.mesatech.solicitudes_service.kafka;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record SolicitudCreada(
        @NotBlank @Pattern(regexp="[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String eventId,
        @NotBlank @Pattern(regexp="SOLICITUD_CREADA") String tipoEvento,
        @NotNull Instant fechaEvento,
        @NotNull @Positive Long solicitudId,
        @NotBlank @Size(max=100) String prioridadNombre) implements EventoKafka {
    public Long entidadId() { return solicitudId; }
}
