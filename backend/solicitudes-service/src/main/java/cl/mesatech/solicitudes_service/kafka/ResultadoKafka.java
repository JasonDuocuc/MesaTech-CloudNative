package cl.mesatech.solicitudes_service.kafka;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="kafka_resultados", indexes=@Index(name="idx_resultado_entidad", columnList="entidad_id"))
public class ResultadoKafka {
    @Id @Column(name="event_id", length=36)
    private String eventId;
    @Column(name="entidad_id", nullable=false)
    private Long entidadId;
    @Column(nullable=false, length=100)
    private String topico;
    @Column(nullable=false, length=100)
    private String grupo;
    @Column(nullable=false)
    private int particion;
    @Column(nullable=false, name="kafka_offset")
    private long offset;
    @Column(nullable=false, length=40)
    private String clave;
    @Column(nullable=false, length=40)
    private String decision;
    @Column(length=100)
    private String valorAnterior;
    @Column(length=100)
    private String valorNuevo;
    @Column(nullable=false)
    private Instant fechaEvento;
    @Column(nullable=false)
    private Instant fechaProcesado;
    protected ResultadoKafka() {}
    public ResultadoKafka(EventoKafka e, String topico, String grupo, int particion, long offset, String clave, String decision, String anterior, String nuevo) {
        this.eventId=e.eventId(); this.entidadId=e.entidadId(); this.topico=topico; this.grupo=grupo;
        this.particion=particion; this.offset=offset; this.clave=clave; this.decision=decision;
        this.valorAnterior=anterior; this.valorNuevo=nuevo; this.fechaEvento=e.fechaEvento(); this.fechaProcesado=Instant.now();
    }
    public ResultadoDto dto() {
        return new ResultadoDto(eventId, entidadId, topico, grupo, particion, offset, clave, decision, valorAnterior, valorNuevo, fechaEvento, fechaProcesado);
    }
}
