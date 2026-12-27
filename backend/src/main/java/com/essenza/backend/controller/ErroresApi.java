package com.essenza.backend.controller;

import com.essenza.backend.service.ImagenInvalidaException;
import com.essenza.backend.service.PagoNoDisponibleException;
import com.essenza.backend.service.PedidoInvalidoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/** Errores que se le explican al cliente. */
@RestControllerAdvice
public class ErroresApi {

    private static final Logger log = LoggerFactory.getLogger(ErroresApi.class);

    @ExceptionHandler(PedidoInvalidoException.class)
    public ResponseEntity<Map<String, String>> pedidoInvalido(PedidoInvalidoException e) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
    }

    @ExceptionHandler(PagoNoDisponibleException.class)
    public ResponseEntity<Map<String, String>> pagoNoDisponible(PagoNoDisponibleException e) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("mensaje", e.getMessage()));
    }

    @ExceptionHandler(ImagenInvalidaException.class)
    public ResponseEntity<Map<String, String>> imagenInvalida(ImagenInvalidaException e) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", e.getMessage()));
    }

    /** Explica el primer dato que no cumple. Si ni siquiera se pudo convertir, el detalle es interno y no se muestra. */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Map<String, String>> datosInvalidos(BindException e) {
        String mensaje = e.getFieldErrors().stream().filter(error -> !error.isBindingFailure())
            .map(FieldError::getDefaultMessage).findFirst().orElse("Los datos enviados no son válidos.");
        return ResponseEntity.badRequest().body(Map.of("mensaje", mensaje));
    }

    /** Por ejemplo, letras donde va el número de pedido. */
    @ExceptionHandler(TypeMismatchException.class)
    public ResponseEntity<Map<String, String>> tipoInvalido(TypeMismatchException e) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", "Los datos enviados no son válidos."));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> cuerpoIlegible(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", "No se pudo leer la información enviada."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> archivoMuyGrande(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
            .body(Map.of("mensaje", "El archivo supera el tamaño máximo permitido (2 MB)."));
    }

    /** Todo lo que no se esperaba: se registra completo del lado del servidor y al cliente solo le llega un 500 genérico. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> errorInterno(Exception e) {
        // Spring ya sabe el código de estos (ruta desconocida, método no permitido, falta un dato): no son fallas nuestras.
        if (e instanceof ErrorResponse conocido) {
            String motivo = e instanceof ResponseStatusException propio ? propio.getReason() : null;
            return ResponseEntity.status(conocido.getStatusCode()).headers(conocido.getHeaders())
                .body(Map.of("mensaje", motivo == null ? "La solicitud no es válida." : motivo));
        }
        log.error("Error no controlado", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(Map.of("mensaje", "Error interno del servidor. Intentá de nuevo más tarde."));
    }
}