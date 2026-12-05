package cl.mesatech.solicitudes_service.kafka;
import jakarta.validation.Validation;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ContratoKafkaTest {
    private static final String ID="00000000-0000-4000-8000-000000000001";
    private static final Instant NOW=Instant.parse("2026-11-28T12:00:00Z");
    @Test void validaContratos() {
        try (var factory=Validation.buildDefaultValidatorFactory()) {
            var v=factory.getValidator();
        var ok = new SolicitudCreada(ID,"SOLICITUD_CREADA",NOW,1L,"Alta");
        var bad = new SolicitudCreada(ID,"SOLICITUD_CREADA",NOW,1L,"");
        assertTrue(v.validate(ok).isEmpty());
        assertTrue(v.validate(bad).stream().anyMatch(x -> x.getPropertyPath().toString().equals("prioridadNombre")));
        var estado = new SolicitudEstado(ID,"SOLICITUD_ESTADO_CAMBIADO",NOW,1L,"EN_PROCESO","RESUELTA");
        var estadoBad = new SolicitudEstado(ID,"SOLICITUD_ESTADO_CAMBIADO",NOW,1L,"EN_PROCESO","INVALIDO");
        assertTrue(v.validate(estado).isEmpty());
        assertTrue(v.validate(estadoBad).stream().anyMatch(x -> x.getPropertyPath().toString().equals("estadoNuevo")));
        }
    }
}
