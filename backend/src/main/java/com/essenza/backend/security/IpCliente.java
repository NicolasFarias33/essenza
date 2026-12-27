package com.essenza.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * Averigua la IP del cliente para limitar los intentos.
 * El camino normal es navegador → Vercel → Render, pero cualquiera puede llamar a Render directamente e
 * inventar X-Forwarded-For. Por eso solo se le cree a ese header si el pedido trae la clave que agrega Vercel.
 */
@Component
public class IpCliente {

    static final String HEADER_PROXY = "X-Proxy-Secret";
    private static final Logger log = LoggerFactory.getLogger(IpCliente.class);

    private final byte[] clave;

    public IpCliente(@Value("${proxy.secret:}") String clave) {
        this.clave = clave.getBytes(StandardCharsets.UTF_8);
        if (clave.isEmpty()) {
            log.warn("Sin PROXY_SECRET los límites por IP se pueden esquivar");
        }
    }

    public String de(HttpServletRequest request) {
        // Vercel pisa X-Forwarded-For con la IP del visitante; los proxies que siguen agregan la suya atrás.
        String reenviada = request.getHeader("X-Forwarded-For");
        if (reenviada != null && !reenviada.isBlank() && (clave.length == 0 || vieneDeLaWeb(request))) {
            return agrupar(reenviada.split(",")[0].strip());
        }
        // Directo a Render: Cloudflare, que está adelante, pone acá la IP de quien se conectó.
        String conectada = request.getHeader("CF-Connecting-IP");
        return agrupar(conectada == null || conectada.isBlank() ? request.getRemoteAddr() : conectada.strip());
    }

    private boolean vieneDeLaWeb(HttpServletRequest request) {
        String recibida = request.getHeader(HEADER_PROXY);
        return recibida != null && MessageDigest.isEqual(clave, recibida.getBytes(StandardCharsets.UTF_8));
    }

    /** Una conexión IPv6 dispone de millones de direcciones: se cuenta por red (/64), no por dirección. */
    private static String agrupar(String ip) {
        if (!ip.contains(":")) {
            return ip;
        }
        try {
            byte[] direccion = InetAddress.getByName("[" + ip + "]").getAddress();
            return direccion.length == 16 ? HexFormat.of().formatHex(Arrays.copyOf(direccion, 8)) : ip;
        } catch (UnknownHostException e) {
            return ip;
        }
    }
}
