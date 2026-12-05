package cl.mesatech.solicitudes_service.kafka;
import java.util.List;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/internal/ep3/resultados")
public class ResultadoController {
    private final ResultadoKafkaRepository repo;
    public ResultadoController(ResultadoKafkaRepository repo) { this.repo=repo; }
    @GetMapping
    public List<ResultadoDto> listar(@RequestParam(required=false) String eventId) {
        if (eventId!=null && !eventId.isBlank()) return repo.findById(eventId).stream().map(ResultadoKafka::dto).toList();
        return repo.findTop100ByOrderByFechaProcesadoDesc().stream().map(ResultadoKafka::dto).toList();
    }
}
