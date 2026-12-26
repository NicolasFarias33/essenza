package com.essenza.backend.dto;

import lombok.Data;

@Data
public class ClienteRequest {
    private String nombre;
    private String email;
    private String telefono;
    private String domicilio;
}
