package cl.mesatech.solicitudes_service.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {
    @Bean
    public JacksonJsonMessageConverter jsonMessageConverter() { return new JacksonJsonMessageConverter(); }
    @Bean
    Queue categoriasQueue() { return new Queue("mesatech.solicitudes.categorias",true); }
    @Bean
    DirectExchange catalogoExchange() { return new DirectExchange("mesatech.catalogo.exchange",true,false); }
    @Bean
    Binding categoriasBinding(Queue categoriasQueue, DirectExchange catalogoExchange) {
        return BindingBuilder.bind(categoriasQueue).to(catalogoExchange).with("categoria.creada");
    }
}
