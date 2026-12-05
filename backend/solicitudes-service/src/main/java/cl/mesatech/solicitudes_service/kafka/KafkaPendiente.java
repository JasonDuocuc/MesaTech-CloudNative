package cl.mesatech.solicitudes_service.kafka;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="kafka_outbox", indexes=@Index(name="idx_kafka_outbox_pendiente", columnList="publicado,secuencia"))
public class KafkaPendiente {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long secuencia;
    @Column(nullable=false, unique=true, length=36)
    private String eventId;
    @Column(nullable=false, length=100)
    private String topico;
    @Column(nullable=false, length=40)
    private String clave;
    @Column(nullable=false, columnDefinition="LONGTEXT")
    private String payload;
    @Column(nullable=false)
    private Instant creado;
    @Column(nullable=false)
    private boolean publicado;
    protected KafkaPendiente() {}
    public KafkaPendiente(String eventId, String topico, String clave, String payload) {
        this.eventId=eventId; this.topico=topico; this.clave=clave; this.payload=payload; this.creado=Instant.now();
    }
    public String getEventId() { return eventId; }
    public String getTopico() { return topico; }
    public String getClave() { return clave; }
    public String getPayload() { return payload; }
    public void marcarPublicado() { publicado=true; }
}
