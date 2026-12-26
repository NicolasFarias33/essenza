package com.essenza.backend.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "productos")
@Data
@DynamicUpdate // Guardar otro dato del producto no pisa el stock que haya cambiado una venta simultánea
public class Producto {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String nombre;
    private String categoria;
    private String descripcion;
    private Double precio;
    private String urlImagen;
    /** Unidades disponibles para vender. Vacío: se vende sin control de stock. */
    private Integer stock;

}
