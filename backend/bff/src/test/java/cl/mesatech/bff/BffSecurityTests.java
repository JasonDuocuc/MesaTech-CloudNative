package cl.mesatech.bff;

import cl.mesatech.bff.client.CatalogoClient;
import cl.mesatech.bff.client.SolicitudesClient;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class BffSecurityTests {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private SolicitudesClient solicitudesClient;

    @MockitoBean
    private CatalogoClient catalogoClient;

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void rechazaSinTokenYValidaV1V2YRoles() throws Exception {
        when(solicitudesClient.deSolicitante(anyString())).thenReturn(List.of(Map.of("id", 1, "titulo", "Test")));

        MockMvc mvc = mockMvc();

        mvc.perform(get("/v1/solicitudes/mias")).andExpect(status().isUnauthorized());

        var clienteJwt = jwt()
                .jwt(j -> j.subject("cliente-oid-1").claim("name", "Cliente Demo").claim("roles", List.of("CLIENTE")))
                .authorities(new SimpleGrantedAuthority("SCOPE_access_as_user"), new SimpleGrantedAuthority("ROLE_CLIENTE"));

        mvc.perform(get("/v1/solicitudes/mias").with(clienteJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1));

        mvc.perform(get("/v2/solicitudes/mias").with(clienteJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("v2"))
                .andExpect(jsonPath("$.total").value(1));

        mvc.perform(post("/v1/catalogo/categorias")
                        .with(clienteJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Bloqueada\"}"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/v1/seguimiento/prioridades").with(clienteJwt))
                .andExpect(status().isForbidden());
    }
}
