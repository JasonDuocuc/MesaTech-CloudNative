package cl.mesatech.solicitudes_service.kafka;
import java.time.Instant;
public record ResultadoDto(String eventId, Long entidadId, String topico, String grupo, int particion, long offset, String clave, String decision, String valorAnterior, String valorNuevo, Instant fechaEvento, Instant fechaProcesado) {}
