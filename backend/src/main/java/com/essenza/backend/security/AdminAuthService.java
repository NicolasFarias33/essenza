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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Valida la contraseña del panel y emite tokens firmados con vencimiento.
 * La firma depende de la contraseña: si se cambia, las sesiones abiertas dejan de servir.
 */
@Service
public class AdminAuthService {

    public static final Duration DURACION_SESION = Duration.ofHours(4);

    private final byte[] password;
    private final SecretKeySpec claveFirma;
    /** Sesiones cerradas que todavía no vencieron. Un reinicio las olvida, pero igual vencen a las 4 horas. */
    private final Set<String> cerradas = ConcurrentHashMap.newKeySet();

    public AdminAuthService(@Value("${admin.password}") String password) throws GeneralSecurityException {
        if (password == null || password.length() < 12) {
            throw new IllegalStateException("Falta configurar la variable ADMIN_PASSWORD (mínimo 12 caracteres)");
        }
        this.password = password.getBytes(StandardCharsets.UTF_8);
        byte[] clave = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(new PBEKeySpec(password.toCharArray(),
                "essenza-admin-token".getBytes(StandardCharsets.UTF_8), 100_000, 256))
            .getEncoded();
        this.claveFirma = new SecretKeySpec(clave, "HmacSHA256");
    }

    public boolean passwordCorrecta(String intento) {
        return intento != null && MessageDigest.isEqual(password, intento.getBytes(StandardCharsets.UTF_8));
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
        return !vencido(token) && !cerradas.contains(token);
    }

    /** Desde acá el token no sirve más, aunque alguien se haya quedado con una copia. */
    public void cerrarSesion(String token) {
        if (tokenValido(token)) {
            cerradas.removeIf(AdminAuthService::vencido);
            cerradas.add(token);
        }
    }

    private static boolean vencido(String token) {
        return Instant.now().getEpochSecond() >= Long.parseLong(token.substring(0, token.indexOf('.')));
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
