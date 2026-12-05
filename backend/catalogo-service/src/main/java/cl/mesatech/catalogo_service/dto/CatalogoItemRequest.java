package cl.mesatech.catalogo_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CatalogoItemRequest(
        @NotBlank @Size(max=100) String nombre
) {
}