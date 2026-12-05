package cl.mesatech.bff.controller;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

@RestController
@RequestMapping("/v1/seguimiento")
public class SeguimientoController {
    private final RestClient solicitudes;
    private final RestClient catalogo;
    public SeguimientoController(@Qualifier("solicitudesRestClient") RestClient solicitudes, @Qualifier("catalogoRestClient") RestClient catalogo) {
        this.solicitudes=solicitudes; this.catalogo=catalogo;
    }
    @GetMapping("/solicitudes")
    @PreAuthorize("hasAnyRole('OPERADOR','ADMINISTRADOR')")
    public Object solicitudes(@RequestParam(required=false) String eventId) { return consultar(solicitudes,eventId); }
    @GetMapping("/prioridades")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public Object prioridades(@RequestParam(required=false) String eventId) { return consultar(catalogo,eventId); }
    private Object consultar(RestClient client,String id) {
        return client.get().uri(b -> {
            b.path("/internal/ep3/resultados");
            if (id!=null && !id.isBlank()) b.queryParam("eventId",id);
            return b.build();
        }).retrieve().body(Object.class);
    }
}
