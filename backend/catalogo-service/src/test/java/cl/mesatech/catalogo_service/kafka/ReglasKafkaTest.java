package cl.mesatech.catalogo_service.kafka;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ReglasKafkaTest {
    @Test void reglas() {
        assertEquals("CORRECCION_FORMATO", ReglasKafka.prioridad(" Alta ","ALTA"));
        assertEquals("REQUIERE_REVISION", ReglasKafka.prioridad("Alta","Urgente"));
    }
}
