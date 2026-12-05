package cl.mesatech.solicitudes_service.kafka;

import java.util.Locale;

public final class ReglasKafka {
    private ReglasKafka() {}
    public static String normalizar(String nombre) {
        return nombre.strip().replaceAll("(?U)\\s+", " ").toLowerCase(Locale.ROOT);
    }
    public static String creacion(String prioridad) {
        return normalizar(prioridad).equals("alta") ? "ATENCION_PREFERENTE" : "ATENCION_NORMAL";
    }
    public static String estado(String nuevo) {
        return nuevo.equals("RESUELTA") || nuevo.equals("CERRADA") ? "SALE_DE_ATENCION" : "CONTINUA_SEGUIMIENTO";
    }
    public static boolean transicion(String anterior, String nuevo) {
        return switch (anterior) {
            case "CREADA" -> nuevo.equals("ASIGNADA") || nuevo.equals("CANCELADA");
            case "ASIGNADA" -> nuevo.equals("EN_PROCESO") || nuevo.equals("CANCELADA");
            case "EN_PROCESO" -> nuevo.equals("RESUELTA") || nuevo.equals("CANCELADA");
            case "RESUELTA" -> nuevo.equals("CERRADA");
            default -> false;
        };
    }
}
