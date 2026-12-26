package com.essenza.backend.dto;

import lombok.Data;

@Data
public class ProductoRequest {
    private String nombre;
    private String categoria;
    private String descripcion;
    private Double precio;
    /** Vacío: sin control de stock. */
    private Integer stock;
    /** El stock que mostraba el panel al empezar a editar. Si es igual a stock, no se toca. */
    private Integer stockAnterior;
}
