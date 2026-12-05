package cl.mesatech.solicitudes_service.kafka;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/internal/ep3/lag")
@ConditionalOnProperty(name="mesatech.lag.enabled", havingValue="true")
public class ControlLag {
    private final KafkaListenerEndpointRegistry registry;
    private final KafkaListeners listeners;
    public ControlLag(KafkaListenerEndpointRegistry registry, KafkaListeners listeners) { this.registry=registry; this.listeners=listeners; }
    private ConcurrentMessageListenerContainer<?,?> container() {
        return (ConcurrentMessageListenerContainer<?,?>) registry.getListenerContainer("creadas");
    }
    @PostMapping("/config")
    public synchronized Map<String,Object> config(@RequestParam int concurrencia, @RequestParam int demoraMs) {
        if ((concurrencia!=1 && concurrencia!=3) || demoraMs<0 || demoraMs>1000) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        var c=container(); c.stop(); c.setConcurrency(concurrencia); listeners.demora(demoraMs); c.start();
        return Map.of("concurrencia",concurrencia,"demoraMs",demoraMs);
    }
    @PostMapping("/pausar")
    public Map<String,Object> pausar() { container().pause(); return Map.of("solicitado",true); }
    @PostMapping("/reanudar")
    public Map<String,Object> reanudar() { container().resume(); return Map.of("solicitado",true); }
    @GetMapping
    public Map<String,Object> estado() { var c=container(); return Map.of("pausado",c.isContainerPaused(),"concurrencia",c.getConcurrency()); }
}
