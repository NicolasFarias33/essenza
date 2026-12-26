package com.essenza.backend.service;

/** Mercado Pago no respondió o rechazó la operación. El mensaje se le muestra al cliente. */
public class PagoNoDisponibleException extends RuntimeException {
    public PagoNoDisponibleException(Throwable causa) {
        super("No pudimos conectarnos con Mercado Pago. Probá de nuevo en unos minutos.", causa);
    }
}
