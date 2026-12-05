package cl.mesatech.solicitudes_service.kafka;

import jakarta.validation.constraints.*;
import java.time.Instant;

public record SolicitudEstado(
        @NotBlank @Pattern(regexp="[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}") String eventId,
        @NotBlank @Pattern(regexp="SOLICITUD_ESTADO_CAMBIADO") String tipoEvento,
        @NotNull Instant fechaEvento,
        @NotNull @Positive Long solicitudId,
        @NotBlank @Pattern(regexp="CREADA|ASIGNADA|EN_PROCESO|RESUELTA|CERRADA|CANCELADA") String estadoAnterior, @NotBlank @Pattern(regexp="CREADA|ASIGNADA|EN_PROCESO|RESUELTA|CERRADA|CANCELADA") String estadoNuevo) implements EventoKafka {
    public Long entidadId() { return solicitudId; }
}
