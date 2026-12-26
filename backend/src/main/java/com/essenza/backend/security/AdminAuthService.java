package com.essenza.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * Valida la contraseña del panel y emite tokens firmados con vencimiento.
 * La firma depende de la contraseña: si se cambia, las sesiones abiertas dejan de servir.
 */
@Service
public class AdminAuthService {

    static final Duration DURACION_SESION = Duration.ofHours(8);
    static final int MAX_FALLOS = 10;
    private static final Duration VENTANA_FALLOS = Duration.ofMinutes(1);

    private final byte[] password;
    private final SecretKeySpec claveFirma;

    private int fallos;
    private Instant inicioVentana = Instant.EPOCH;

    public AdminAuthService(@Value("${admin.password}") String password) throws GeneralSecurityException {
        if (password.isBlank()) {
            throw new IllegalStateException("Falta configurar la variable ADMIN_PASSWORD");
        }
        this.password = password.getBytes(StandardCharsets.UTF_8);
        byte[] clave = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(new PBEKeySpec(password.toCharArray(),
                "essenza-admin-token".getBytes(StandardCharsets.UTF_8), 100_000, 256))
            .getEncoded();
        this.claveFirma = new SecretKeySpec(clave, "HmacSHA256");
    }

    /** Límite global de intentos fallidos, para frenar la prueba masiva de contraseñas. */
    public synchronized boolean demasiadosIntentos() {
        if (Instant.now().isAfter(inicioVentana.plus(VENTANA_FALLOS))) {
            fallos = 0;
        }
        return fallos >= MAX_FALLOS;
    }

    public synchronized boolean passwordCorrecta(String intento) {
        if (intento != null && MessageDigest.isEqual(password, intento.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        if (fallos == 0) {
            inicioVentana = Instant.now();
        }
        fallos++;
        return false;
    }

    public String crearToken() {
        return crearToken(Instant.now().plus(DURACION_SESION));
    }

    String crearToken(Instant vencimiento) {
        String vence = Long.toString(vencimiento.getEpochSecond());
        return vence + "." + firmar(vence);
    }

    public boolean tokenValido(String token) {
        if (token == null) {
            return false;
        }
        int punto = token.indexOf('.');
        if (punto < 1) {
            return false;
        }
        String vence = token.substring(0, punto);
        byte[] firma = token.substring(punto + 1).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(firmar(vence).getBytes(StandardCharsets.UTF_8), firma)) {
            return false;
        }
        return Instant.now().getEpochSecond() < Long.parseLong(vence);
    }

    private String firmar(String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(claveFirma);
            return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
