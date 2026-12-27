package com.essenza.backend.service;

/** La foto del producto no sirve. El mensaje se le muestra al dueño en el panel. */
public class ImagenInvalidaException extends RuntimeException {
    public ImagenInvalidaException(String mensaje) {
        super(mensaje);
    }
}
