package com.essenza.backend.security;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

/** Ventana deslizante del limitador, sin Spring de por medio. */
class LimitadorPeticionesTests {

    @Test
    void frenaCuandoSeGastaElLimite() {
        LimitadorPeticiones limite = new LimitadorPeticiones();
        Duration ventana = Duration.ofMinutes(1);
        assertFalse(limite.demasiado("ip", 2, ventana));
        limite.registrar("ip");
        assertFalse(limite.demasiado("ip", 2, ventana));
        limite.registrar("ip");
        assertTrue(limite.demasiado("ip", 2, ventana));
    }

    @Test
    void cadaClaveTieneSuCupo() {
        LimitadorPeticiones limite = new LimitadorPeticiones();
        Duration ventana = Duration.ofMinutes(1);
        limite.registrar("una");
        limite.registrar("una");
        assertTrue(limite.demasiado("una", 2, ventana));
        assertFalse(limite.demasiado("otra", 2, ventana));
    }

    @Test
    void olvidaAQuienNoVolvio() {
        LimitadorPeticiones limite = new LimitadorPeticiones();
        Instant inicio = Instant.now();
        for (int i = 0; i < 50; i++) {
            limite.registrar("visita-" + i, inicio);
        }
        limite.registrar("reciente", inicio.plus(Duration.ofMinutes(50)));
        limite.registrar("nueva", inicio.plus(Duration.ofMinutes(61)));
        assertEquals(2, limite.claves());
    }
}