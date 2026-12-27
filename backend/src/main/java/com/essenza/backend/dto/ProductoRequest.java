package com.essenza.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProductoRequest {
    @NotBlank(message = "Falta el nombre del producto.")
    @Size(max = 200, message = "El nombre no puede tener más de 200 caracteres.")
    private String nombre;

    @Size(max = 100, message = "La categoría no puede tener más de 100 caracteres.")
    private String categoria;

    /** 255 es lo que entra en la columna de la base. */
    @Size(max = 255, message = "La descripción no puede tener más de 255 caracteres.")
    private String descripcion;

    @NotNull(message = "Falta el precio.")
    @Positive(message = "El precio tiene que ser mayor a cero.")
    private Double precio;

    /** Vacío: sin control de stock. */
    @PositiveOrZero(message = "El stock no puede ser negativo.")
    private Integer stock;

    /** El stock que mostraba el panel al empezar a editar. Si es igual a stock, no se toca. */
    private Integer stockAnterior;
}