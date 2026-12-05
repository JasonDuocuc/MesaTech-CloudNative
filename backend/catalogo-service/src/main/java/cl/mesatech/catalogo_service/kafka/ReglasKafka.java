package cl.mesatech.catalogo_service.kafka;

import java.util.Locale;

public final class ReglasKafka {
    private ReglasKafka() {}
    public static String normalizar(String nombre) {
        return nombre.strip().replaceAll("(?U)\\s+", "").toLowerCase(Locale.ROOT);
    }
    public static String prioridad(String anterior, String nuevo) {
        return normalizar(anterior).equals(normalizar(nuevo)) ? "CORRECCION_FORMATO" : "REQUIERE_REVISION";
    }
}
