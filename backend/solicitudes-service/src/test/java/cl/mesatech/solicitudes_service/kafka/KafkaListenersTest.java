package cl.mesatech.solicitudes_service.kafka;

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

    private static final String ID_1 = "00000000-0000-4000-8000-000000000101";
    private static final String ID_2 = "00000000-0000-4000-8000-000000000102";
    private static final String ID_3 = "00000000-0000-4000-8000-000000000103";
    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    @Test
    void deserializaEventosYMalformados() {
        var deserializer = new EventoDeserializer();
        String jsonCreada = """
                {"eventId":"00000000-0000-4000-8000-000000000101","tipoEvento":"SOLICITUD_CREADA","fechaEvento":"2026-12-01T12:00:00Z","solicitudId":10,"prioridadNombre":"Alta"}
                """;
        String jsonEstado = """
                {"eventId":"00000000-0000-4000-8000-000000000102","tipoEvento":"SOLICITUD_ESTADO_CAMBIADO","fechaEvento":"2026-12-01T12:00:00Z","solicitudId":10,"estadoAnterior":"EN_PROCESO","estadoNuevo":"RESUELTA"}
                """;
        assertInstanceOf(SolicitudCreada.class, deserializer.deserialize(Topicos.CREADAS, jsonCreada.getBytes(StandardCharsets.UTF_8)));
        assertInstanceOf(SolicitudEstado.class, deserializer.deserialize(Topicos.ESTADOS, jsonEstado.getBytes(StandardCharsets.UTF_8)));
        assertNull(deserializer.deserialize(Topicos.CREADAS, "{malformed".getBytes(StandardCharsets.UTF_8)));
        assertNull(deserializer.deserialize("topico.desconocido", jsonCreada.getBytes(StandardCharsets.UTF_8)));
        assertNull(deserializer.deserialize(Topicos.CREADAS, null));
    }

    @Test
    void rechazaInvalidoYProcesaValidoConMismaKey() {
        try (ValidatorFactory vf = Validation.buildDefaultValidatorFactory()) {
            ResultadoKafkaService service = mock(ResultadoKafkaService.class);
            when(service.procesar(any(), anyString())).thenReturn("ATENCION_PREFERENTE");
            OperacionLog log = mock(OperacionLog.class);
            KafkaListeners listeners = new KafkaListeners(vf.getValidator(), service, log);

            var invalido = new SolicitudCreada(ID_1, "SOLICITUD_CREADA", NOW, 50L, "");
            var recInvalido = new ConsumerRecord<>(Topicos.CREADAS, 0, 1L, "50", invalido);
            listeners.creadas(recInvalido);

            verify(service, never()).procesar(any(), anyString());
            verify(log).consumo(recInvalido, Topicos.GRUPO_CREADAS, "RECHAZADO", "prioridadNombre:NotBlank");

            var valido = new SolicitudCreada(ID_2, "SOLICITUD_CREADA", NOW, 50L, "Alta");
            var recValido = new ConsumerRecord<>(Topicos.CREADAS, 0, 2L, "50", valido);
            listeners.creadas(recValido);

            verify(service, times(1)).procesar(recValido, Topicos.GRUPO_CREADAS);
            verify(log).consumo(recValido, Topicos.GRUPO_CREADAS, "GUARDADO", "ATENCION_PREFERENTE");
        }
    }

    @Test
    void rechazaKeyDistintaYTransicionInvalida() {
        try (ValidatorFactory vf = Validation.buildDefaultValidatorFactory()) {
            ResultadoKafkaService service = mock(ResultadoKafkaService.class);
            OperacionLog log = mock(OperacionLog.class);
            KafkaListeners listeners = new KafkaListeners(vf.getValidator(), service, log);

            var keyMala = new SolicitudCreada(ID_1, "SOLICITUD_CREADA", NOW, 50L, "Media");
            var recKeyMala = new ConsumerRecord<>(Topicos.CREADAS, 1, 0L, "99", keyMala);
            listeners.creadas(recKeyMala);

            var transMala = new SolicitudEstado(ID_2, "SOLICITUD_ESTADO_CAMBIADO", NOW, 50L, "CREADA", "RESUELTA");
            var recTransMala = new ConsumerRecord<>(Topicos.ESTADOS, 1, 1L, "50", transMala);
            listeners.estados(recTransMala);

            var nulo = new ConsumerRecord<String, SolicitudCreada>(Topicos.CREADAS, 1, 2L, "50", null);
            listeners.creadas(nulo);

            verify(service, never()).procesar(any(), anyString());
            verify(log).consumo(recKeyMala, Topicos.GRUPO_CREADAS, "RECHAZADO", "key:no_coincide_con_entidad");
            verify(log).consumo(recTransMala, Topicos.GRUPO_ESTADOS, "RECHAZADO", "estadoNuevo:transicion_invalida");
            verify(log).consumo(nulo, Topicos.GRUPO_CREADAS, "RECHAZADO", "payload:JSON_o_tipo_invalido");
        }
    }

    @Test
    void aplicaReglasYDeDuplicaPorEventId() {
        ResultadoKafkaRepository repo = mock(ResultadoKafkaRepository.class);
        when(repo.existsById(ID_1)).thenReturn(false).thenReturn(true);
        when(repo.existsById(ID_2)).thenReturn(false);
        when(repo.existsById(ID_3)).thenReturn(false);

        ResultadoKafkaService service = new ResultadoKafkaService(repo);

        var pref = new ConsumerRecord<String, EventoKafka>(
                Topicos.CREADAS, 0, 10L, "1", new SolicitudCreada(ID_1, "SOLICITUD_CREADA", NOW, 1L, "  ALTA "));
        assertEquals("ATENCION_PREFERENTE", service.procesar(pref, Topicos.GRUPO_CREADAS));
        assertEquals("DUPLICADO", service.procesar(pref, Topicos.GRUPO_CREADAS));

        var norm = new ConsumerRecord<String, EventoKafka>(
                Topicos.CREADAS, 1, 11L, "2", new SolicitudCreada(ID_2, "SOLICITUD_CREADA", NOW, 2L, "Media"));
        assertEquals("ATENCION_NORMAL", service.procesar(norm, Topicos.GRUPO_CREADAS));

        var sale = new ConsumerRecord<String, EventoKafka>(
                Topicos.ESTADOS, 2, 12L, "3", new SolicitudEstado(ID_3, "SOLICITUD_ESTADO_CAMBIADO", NOW, 3L, "EN_PROCESO", "RESUELTA"));
        assertEquals("SALE_DE_ATENCION", service.procesar(sale, Topicos.GRUPO_ESTADOS));

        ArgumentCaptor<ResultadoKafka> captor = ArgumentCaptor.forClass(ResultadoKafka.class);
        verify(repo, times(3)).saveAndFlush(captor.capture());
        assertEquals("ATENCION_PREFERENTE", captor.getAllValues().get(0).dto().decision());
        assertEquals("ATENCION_NORMAL", captor.getAllValues().get(1).dto().decision());
        assertEquals("SALE_DE_ATENCION", captor.getAllValues().get(2).dto().decision());
        assertEquals("EN_PROCESO", captor.getAllValues().get(2).dto().valorAnterior());
        assertEquals("RESUELTA", captor.getAllValues().get(2).dto().valorNuevo());
    }
}
