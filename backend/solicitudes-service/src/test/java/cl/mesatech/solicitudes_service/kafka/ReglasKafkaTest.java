package cl.mesatech.solicitudes_service.kafka;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ReglasKafkaTest {
    @Test void reglas() {
        assertEquals("ATENCION_PREFERENTE",ReglasKafka.creacion(" ALTA "));
        assertEquals("ATENCION_NORMAL",ReglasKafka.creacion("Media"));
        assertEquals("SALE_DE_ATENCION",ReglasKafka.estado("RESUELTA"));
        assertEquals("SALE_DE_ATENCION",ReglasKafka.estado("CERRADA"));
        assertEquals("CONTINUA_SEGUIMIENTO",ReglasKafka.estado("EN_PROCESO"));
        assertTrue(ReglasKafka.transicion("ASIGNADA","EN_PROCESO"));
        assertFalse(ReglasKafka.transicion("CERRADA","CREADA"));
    }
}
