package com.essenza.backend.service;

/** Los datos del pedido no sirven. El mensaje se le muestra al cliente. */
public class PedidoInvalidoException extends RuntimeException {
    public PedidoInvalidoException(String mensaje) {
        super(mensaje);
    }
}
