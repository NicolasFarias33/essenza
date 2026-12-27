package com.essenza.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

/**
 * Llamadas a la API de Orders de Mercado Pago. La misma API sirve para Checkout Pro y para el QR.
 * Los datos de la tarjeta nunca pasan por la tienda: se cargan en la página de Mercado Pago.
 */
@Component
public class MercadoPagoClient {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoClient.class);

    private final RestClient http;
    private final String token;
    private final String claveWebhook;
    private final String cajaQr;

    public MercadoPagoClient(@Value("${mercadopago.url}") String url,
                             @Value("${mercadopago.access_token}") String token,
                             @Value("${mercadopago.webhook_secret}") String claveWebhook,
                             @Value("${mercadopago.qr_caja}") String cajaQr) {
        var fabrica = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder().baseUrl(url)
            .requestFactory(new BufferingClientHttpRequestFactory(fabrica)).build();
        this.token = token.strip();
        this.claveWebhook = claveWebhook.strip();
        this.cajaQr = cajaQr.strip();
        if (this.token.isEmpty()) {
            log.warn("Falta MP_ACCESS_TOKEN: la tienda funciona, pero sin pago online");
        } else if (this.claveWebhook.isEmpty()) {
            log.warn("Falta MP_WEBHOOK_SECRET: se rechazan los avisos de Mercado Pago. "
                + "Un pago solo se registra si el cliente vuelve a la página de su pedido");
        }
    }

    public boolean disponible() {
        return !token.isEmpty();
    }

    public boolean qrDisponible() {
        return disponible() && !cajaQr.isEmpty();
    }

    String cajaQr() {
        return cajaQr;
    }

    /** Repetir la llamada con la misma clave de idempotencia no crea otra orden. */
    OrdenMp crear(Map<String, Object> orden, String idempotencia) {
        return http.post().uri("/v1/orders")
            .header("Authorization", "Bearer " + token)
            .header("X-Idempotency-Key", idempotencia)
            .contentType(MediaType.APPLICATION_JSON)
            .body(orden)
            .retrieve().body(OrdenMp.class);
    }

    OrdenMp buscar(String ordenId) {
        return http.get().uri("/v1/orders/{id}", ordenId)
            .header("Authorization", "Bearer " + token)
            .retrieve().body(OrdenMp.class);
    }

    void cancelar(String ordenId) {
        http.post().uri("/v1/orders/{id}/cancel", ordenId)
            .header("Authorization", "Bearer " + token)
            .header("X-Idempotency-Key", "cancelar-" + ordenId)
            .retrieve().toBodilessEntity();
    }

    /** Comprueba que el aviso lo haya firmado Mercado Pago con la clave secreta de la aplicación. */
    boolean firmaValida(String firma, String requestId, String dataId) {
        if (claveWebhook.isEmpty() || firma == null) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String parte : firma.split(",")) {
            String[] par = parte.split("=", 2);
            if (par.length == 2 && par[0].strip().equals("ts")) {
                ts = par[1].strip();
            } else if (par.length == 2 && par[0].strip().equals("v1")) {
                v1 = par[1].strip();
            }
        }
        if (ts == null || v1 == null) {
            return false;
        }
        // No se rechaza por antigüedad: Mercado Pago reintenta durante días y no aclara si vuelve a firmar ni en
        // qué unidad viene ts. Un aviso repetido no hace daño: el estado del pago siempre se le consulta a ellos.
        String firmado = (dataId == null ? "" : "id:" + dataId.toLowerCase(Locale.ROOT) + ";")
            + (requestId == null ? "" : "request-id:" + requestId + ";")
            + "ts:" + ts + ";";
        return MessageDigest.isEqual(hmac(firmado).getBytes(StandardCharsets.UTF_8),
            v1.getBytes(StandardCharsets.UTF_8));
    }

    private String hmac(String datos) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(claveWebhook.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
