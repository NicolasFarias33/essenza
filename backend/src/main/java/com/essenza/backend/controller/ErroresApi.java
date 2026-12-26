package com.essenza.backend.controller;

import com.essenza.backend.service.PagoNoDisponibleException;
import com.essenza.backend.service.PedidoInvalidoException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Errores que se le explican al cliente. */
@RestControllerAdvice
public class ErroresApi {

    @ExceptionHandler(PedidoInvalidoException.class)
    public ResponseEntity<Map<String, String>> pedidoInvalido(PedidoInvalidoException e) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
    }

    @ExceptionHandler(PagoNoDisponibleException.class)
    public ResponseEntity<Map<String, String>> pagoNoDisponible(PagoNoDisponibleException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("mensaje", e.getMessage()));
    }
}
