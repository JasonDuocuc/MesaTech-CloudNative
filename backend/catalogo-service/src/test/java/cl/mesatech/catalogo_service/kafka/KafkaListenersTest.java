package cl.mesatech.catalogo_service.kafka;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KafkaListenersTest {

    private static final String ID_1 = "00000000-0000-4000-8000-000000000201";
    private static final String ID_2 = "00000000-0000-4000-8000-000000000202";
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    @Test
    void deserializaPrioridadYMalformados() {
        var deserializer = new EventoDeserializer();
        String json = """
                {"eventId":"00000000-0000-4000-8000-000000000201","tipoEvento":"PRIORIDAD_MODIFICADA","fechaEvento":"2026-12-01T12:00:00Z","prioridadId":5,"nombreAnterior":"Alta","nombreNuevo":"ALTA"}
                """;
        assertInstanceOf(PrioridadModificada.class, deserializer.deserialize(Topicos.PRIORIDADES, json.getBytes(StandardCharsets.UTF_8)));
        assertNull(deserializer.deserialize(Topicos.PRIORIDADES, "{invalido".getBytes(StandardCharsets.UTF_8)));
        assertNull(deserializer.deserialize("otro", json.getBytes(StandardCharsets.UTF_8)));
        assertNull(deserializer.deserialize(Topicos.PRIORIDADES, null));
    }

    @Test
    void rechazaInvalidoYProcesaValidoConMismaKey() {
        try (ValidatorFactory vf = Validation.buildDefaultValidatorFactory()) {
            ResultadoKafkaService service = mock(ResultadoKafkaService.class);
            when(service.procesar(any(), anyString())).thenReturn("CORRECCION_FORMATO");
            OperacionLog log = mock(OperacionLog.class);
            KafkaListeners listeners = new KafkaListeners(vf.getValidator(), service, log);

            var invalido = new PrioridadModificada(ID_1, "PRIORIDAD_MODIFICADA", NOW, 5L, "Alta", "");
            var recInvalido = new ConsumerRecord<>(Topicos.PRIORIDADES, 2, 0L, "5", invalido);
            listeners.prioridades(recInvalido);

            verify(service, never()).procesar(any(), anyString());
            verify(log).consumo(recInvalido, Topicos.GRUPO_PRIORIDADES, "RECHAZADO", "nombreNuevo:NotBlank");

            var valido = new PrioridadModificada(ID_2, "PRIORIDAD_MODIFICADA", NOW, 5L, "Alta", "ALTA");
            var recValido = new ConsumerRecord<>(Topicos.PRIORIDADES, 2, 1L, "5", valido);
            listeners.prioridades(recValido);

            verify(service, times(1)).procesar(recValido, Topicos.GRUPO_PRIORIDADES);
            verify(log).consumo(recValido, Topicos.GRUPO_PRIORIDADES, "GUARDADO", "CORRECCION_FORMATO");
        }
    }

    @Test
    void rechazaKeyDistintaYSinCambio() {
        try (ValidatorFactory vf = Validation.buildDefaultValidatorFactory()) {
            ResultadoKafkaService service = mock(ResultadoKafkaService.class);
            OperacionLog log = mock(OperacionLog.class);
            KafkaListeners listeners = new KafkaListeners(vf.getValidator(), service, log);

            var keyMala = new PrioridadModificada(ID_1, "PRIORIDAD_MODIFICADA", NOW, 5L, "Alta", "ALTA");
            var recKeyMala = new ConsumerRecord<>(Topicos.PRIORIDADES, 0, 1L, "9", keyMala);
            listeners.prioridades(recKeyMala);

            var sinCambio = new PrioridadModificada(ID_2, "PRIORIDAD_MODIFICADA", NOW, 5L, "Alta", "Alta");
            var recSinCambio = new ConsumerRecord<>(Topicos.PRIORIDADES, 0, 2L, "5", sinCambio);
            listeners.prioridades(recSinCambio);

            verify(service, never()).procesar(any(), anyString());
            verify(log).consumo(recKeyMala, Topicos.GRUPO_PRIORIDADES, "RECHAZADO", "key:no_coincide_con_entidad");
            verify(log).consumo(recSinCambio, Topicos.GRUPO_PRIORIDADES, "RECHAZADO", "nombreNuevo:sin_cambio");
        }
    }

    @Test
    void aplicaReglasPrioridadYDeDuplicaPorEventId() {
        ResultadoKafkaRepository repo = mock(ResultadoKafkaRepository.class);
        when(repo.existsById(ID_1)).thenReturn(false).thenReturn(true);
        when(repo.existsById(ID_2)).thenReturn(false);

        ResultadoKafkaService service = new ResultadoKafkaService(repo);

        var formato = new ConsumerRecord<String, EventoKafka>(
                Topicos.PRIORIDADES, 0, 1L, "5", new PrioridadModificada(ID_1, "PRIORIDAD_MODIFICADA", NOW, 5L, "Muy Alta", "muy  alta "));
        assertEquals("CORRECCION_FORMATO", service.procesar(formato, Topicos.GRUPO_PRIORIDADES));
        assertEquals("DUPLICADO", service.procesar(formato, Topicos.GRUPO_PRIORIDADES));

        var revision = new ConsumerRecord<String, EventoKafka>(
                Topicos.PRIORIDADES, 0, 2L, "5", new PrioridadModificada(ID_2, "PRIORIDAD_MODIFICADA", NOW, 5L, "Critica", "Crítica"));
        assertEquals("REQUIERE_REVISION", service.procesar(revision, Topicos.GRUPO_PRIORIDADES));

        ArgumentCaptor<ResultadoKafka> captor = ArgumentCaptor.forClass(ResultadoKafka.class);
        verify(repo, times(2)).saveAndFlush(captor.capture());
        assertEquals("CORRECCION_FORMATO", captor.getAllValues().get(0).dto().decision());
        assertEquals("REQUIERE_REVISION", captor.getAllValues().get(1).dto().decision());
    }
}
