package com.essenza.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.net.http.HttpClient;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Avisa por mail al cliente y al administrador cuando entra un pedido.
 * Usa la API web de Brevo porque el plan gratis de Render bloquea SMTP.
 * Si un mail falla, el pedido queda guardado igual.
 */
@Service
public class NotificacionService {

    private static final Logger log = LoggerFactory.getLogger(NotificacionService.class);
    /** Evita que usen la tienda para llenar de mails una casilla ajena. */
    static final int MAX_MAILS_POR_HORA = 5;

    private final RestClient http;
    private final String apiKey;
    private final String remitente;
    private final String admin;
    private final Map<String, List<Instant>> enviados = new HashMap<>();

    public NotificacionService(@Value("${brevo.url}") String url,
                               @Value("${brevo.api_key}") String apiKey,
                               @Value("${mail.remitente}") String remitente,
                               @Value("${mail.admin}") String admin) {
        var fabrica = new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(15));
        this.http = RestClient.builder().baseUrl(url)
            // Envía el cuerpo con Content-Length en vez de por partes
            .requestFactory(new BufferingClientHttpRequestFactory(fabrica)).build();
        this.apiKey = apiKey.strip();
        this.remitente = remitente.strip();
        this.admin = admin.strip();
        if (this.apiKey.isEmpty()) {
            log.warn("Falta BREVO_API_KEY: los pedidos se guardan, pero no se envían avisos por mail");
        }
    }

    @Async
    @TransactionalEventListener
    public void alCrearPedido(PedidoCreado pedido) {
        if (apiKey.isEmpty()) {
            log.warn("Pedido #{} sin avisos por mail: falta BREVO_API_KEY", pedido.id());
            return;
        }
        enviar(pedido.id(), "administrador", admin, pedido.email(),
            "Nuevo pedido #" + pedido.id() + (pedido.pagado() ? " PAGADO - " : " - ") + pesos(pedido.total()),
            mailAdmin(pedido));
        if (puedeRecibir(pedido.email())) {
            enviar(pedido.id(), "cliente", pedido.email(), admin,
                "Recibimos tu pedido #" + pedido.id() + " - Essenza", mailCliente(pedido));
        } else {
            log.warn("Pedido #{}: no se avisa al cliente, superó el límite de mails por hora", pedido.id());
        }
    }

    private void enviar(Long pedidoId, String quien, String para, String responderA, String asunto, String html) {
        try {
            http.post().uri("/v3/smtp/email")
                .header("api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                    "sender", Map.of("name", "Essenza", "email", remitente),
                    "to", List.of(Map.of("email", para)),
                    "replyTo", Map.of("email", responderA),
                    "subject", asunto,
                    "htmlContent", html))
                .retrieve()
                .toBodilessEntity();
            log.info("Pedido #{}: mail enviado al {}", pedidoId, quien);
        } catch (Exception e) {
            log.error("Pedido #{}: no se pudo enviar el mail al {}: {}", pedidoId, quien, e.getMessage());
        }
    }

    synchronized boolean puedeRecibir(String email) {
        Instant haceUnaHora = Instant.now().minus(Duration.ofHours(1));
        enviados.values().forEach(envios -> envios.removeIf(i -> i.isBefore(haceUnaHora)));
        enviados.values().removeIf(List::isEmpty);
        List<Instant> envios = enviados.computeIfAbsent(email, k -> new ArrayList<>());
        if (envios.size() >= MAX_MAILS_POR_HORA) {
            return false;
        }
        envios.add(Instant.now());
        return true;
    }

    static String mailCliente(PedidoCreado p) {
        String entrega = p.envio()
            ? "Lo enviamos a <strong>" + esc(p.domicilio()) + "</strong>. Te vamos a contactar al "
                + esc(p.telefono()) + " para coordinar la entrega."
            : "Elegiste <strong>retiro en el local</strong>. Te vamos a contactar al "
                + esc(p.telefono()) + " para coordinar.";
        return plantilla("¡Gracias por tu compra, " + esc(p.nombre()) + "!",
            "<p>Recibimos tu pedido <strong>#" + p.id() + "</strong>.</p>" + detalle(p)
                + (p.pagado() ? "<p>Tu pago con Mercado Pago está <strong>acreditado</strong>.</p>" : "")
                + "<p>" + entrega + "</p>"
                + "<p>Si algún dato está mal, respondé este mail.</p>");
    }

    static String mailAdmin(PedidoCreado p) {
        return plantilla("Nuevo pedido #" + p.id(),
            (p.faltaStock() ? "<p><strong>Atención:</strong> el pago entró cuando el pedido ya no tenía stock "
                + "reservado. Si no lo podés entregar, devolvé el pago desde Mercado Pago.</p>" : "")
                + "<p><strong>Cliente:</strong> " + esc(p.nombre())
                + "<br><strong>Celular:</strong> " + esc(p.telefono())
                + "<br><strong>Mail:</strong> " + esc(p.email())
                + "<br><strong>Entrega:</strong> "
                + (p.envio() ? "Envío a " + esc(p.domicilio()) : "Retiro en el local")
                + "<br><strong>Pago:</strong> "
                + (p.pagado() ? "Acreditado en Mercado Pago" : "A acordar con el cliente") + "</p>"
                + detalle(p) + "<p>Podés gestionarlo desde el panel de administración.</p>");
    }

    private static String detalle(PedidoCreado p) {
        StringBuilder filas = new StringBuilder();
        for (PedidoCreado.Item i : p.items()) {
            filas.append("<tr><td style=\"padding:8px 0;border-bottom:1px solid #333\">").append(esc(i.producto()))
                .append(" x").append(i.cantidad())
                .append("</td><td style=\"padding:8px 0;border-bottom:1px solid #333;text-align:right\">")
                .append(pesos(i.precioUnitario() * i.cantidad())).append("</td></tr>");
        }
        return "<table style=\"width:100%;border-collapse:collapse;color:#D8D8F6\">" + filas
            + "<tr><td style=\"padding:12px 0\"><strong>Total</strong></td>"
            + "<td style=\"padding:12px 0;text-align:right;color:#b5a072\"><strong>" + pesos(p.total())
            + "</strong></td></tr></table>";
    }

    private static String plantilla(String titulo, String contenido) {
        return "<div style=\"background:#000;padding:24px;font-family:Arial,sans-serif\">"
            + "<div style=\"max-width:520px;margin:auto;background:#1a1a1a;color:#D8D8F6;padding:24px;border-radius:8px\">"
            + "<h1 style=\"color:#b5a072;font-family:Georgia,serif;font-size:22px\">" + titulo + "</h1>"
            + contenido + "<p style=\"color:#a8a8b8;font-size:12px\">Essenza - Fragancias de Autor</p></div></div>";
    }

    private static String pesos(double monto) {
        NumberFormat formato = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-AR"));
        formato.setMaximumFractionDigits(2);
        return "$" + formato.format(monto);
    }

    private static String esc(String texto) {
        return HtmlUtils.htmlEscape(texto, "UTF-8");
    }
}
