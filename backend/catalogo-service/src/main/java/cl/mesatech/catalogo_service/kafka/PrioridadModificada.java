package cl.mesatech.catalogo_service.kafka;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record PrioridadModificada(
        @NotBlank @Pattern(regexp="[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String eventId,
        @NotBlank @Pattern(regexp="PRIORIDAD_MODIFICADA") String tipoEvento,
        @NotNull Instant fechaEvento,
        @NotNull @Positive Long prioridadId,
        @NotBlank @Size(max=100) String nombreAnterior, @NotBlank @Size(max=100) String nombreNuevo) implements EventoKafka {
    public Long entidadId() { return prioridadId; }
}
