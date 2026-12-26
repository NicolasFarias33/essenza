package com.essenza.backend.controller;

import com.essenza.backend.security.Publico;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class HealthController {

    @Publico
    @GetMapping("/health")
    public String healthCheck() {
        return "OK - Servidor activo";
    }
}