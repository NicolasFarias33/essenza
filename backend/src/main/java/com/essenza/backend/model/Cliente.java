package com.essenza.backend.model;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

/** Se identifica por el mail. Guarda los datos de su última compra. */
@Data
@Entity
@Table(name = "clientes")
public class Cliente {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    private String nombre;
    private String telefono;
    private String domicilio;
    private LocalDateTime fechaAlta;

    @PrePersist
    protected void onCreate() {
        fechaAlta = LocalDateTime.now();
    }
}
