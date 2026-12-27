package com.essenza.backend.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Ventana deslizante de intentos por clave (la IP del cliente), para frenar el abuso de endpoints.
 * Vive en memoria; con más de una instancia del backend hay que pasarlo a un store compartido.
 */
@Component
public class LimitadorPeticiones {

    /** Más larga que cualquier ventana en uso: pasado ese tiempo, un intento ya no cuenta para nadie. */
    private static final Duration VIDA_MAXIMA = Duration.ofHours(1);

    private final Map<String, Deque<Instant>> historial = new HashMap<>();
    private Instant proximaLimpieza = Instant.EPOCH;

    /** true si la clave ya gastó su cupo dentro de la ventana. No registra nada. */
    public synchronized boolean demasiado(String clave, int max, Duration ventana) {
        podar(clave, ventana);
        Deque<Instant> tiempos = historial.get(clave);
        return tiempos != null && tiempos.size() >= max;
    }

    /** Anota un intento más para la clave. */
    public synchronized void registrar(String clave) {
        registrar(clave, Instant.now());
    }

    synchronized void registrar(String clave, Instant ahora) {
        if (ahora.isAfter(proximaLimpieza)) {
            // Quien no vuelve nunca más se consulta: sin esto, su registro quedaría para siempre.
            historial.values().removeIf(tiempos -> tiempos.peekLast().isBefore(ahora.minus(VIDA_MAXIMA)));
            proximaLimpieza = ahora.plus(VIDA_MAXIMA);
        }
        historial.computeIfAbsent(clave, k -> new ArrayDeque<>()).addLast(ahora);
    }

    synchronized int claves() {
        return historial.size();
    }

    private void podar(String clave, Duration ventana) {
        Deque<Instant> tiempos = historial.get(clave);
        if (tiempos == null) {
            return;
        }
        Instant limite = Instant.now().minus(ventana);
        while (!tiempos.isEmpty() && tiempos.peekFirst().isBefore(limite)) {
            tiempos.removeFirst();
        }
        if (tiempos.isEmpty()) {
            historial.remove(clave);
        }
    }
}