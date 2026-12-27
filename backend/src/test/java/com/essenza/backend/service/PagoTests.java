package com.essenza.backend.service;

import com.essenza.backend.model.Pedido;
import com.essenza.backend.model.Producto;
import com.essenza.backend.repository.PedidoRepository;
import com.essenza.backend.repository.ProductoRepository;
import com.essenza.backend.security.AdminAuthService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Recorre el pago completo con una base en memoria y un Mercado Pago simulado. */
@SpringBootTest(properties = {"mercadopago.access_token=token-de-prueba", "mercadopago.webhook_secret=clave-webhook",
    "mercadopago.qr_caja=CAJA001"})
@AutoConfigureMockMvc
@RecordApplicationEvents
class PagoTests {

    /** Lo que Mercado Pago sabe de cada orden. */
    record Orden(String tipo, String estado, String referencia, String total) {
        Orden con(String nuevoEstado) {
            return new Orden(tipo, nuevoEstado, referencia, total);
        }
    }

    static final Map<String, Orden> ordenes = new ConcurrentHashMap<>();
    static final List<String> creadas = new CopyOnWriteArrayList<>();
    static volatile boolean caido;
    static HttpServer mp;

    @DynamicPropertySource
    static void mercadoPagoSimulado(DynamicPropertyRegistry registro) throws Exception {
        mp = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        mp.setExecutor(Executors.newCachedThreadPool());
        mp.createContext("/v1/orders", PagoTests::atender);
        mp.start();
        registro.add("mercadopago.url", () -> "http://localhost:" + mp.getAddress().getPort());
    }

    static void atender(HttpExchange x) throws java.io.IOException {
        String cuerpo = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String[] ruta = x.getRequestURI().getPath().split("/");
        if (caido) {
            responder(x, 500, "{}");
        } else if (!"Bearer token-de-prueba".equals(x.getRequestHeaders().getFirst("Authorization"))) {
            responder(x, 401, "{}");
        } else if (ruta.length == 3) {
            String id = "ORD" + (creadas.size() + 1);
            creadas.add(x.getRequestHeaders().getFirst("X-Idempotency-Key") + " " + cuerpo);
            ordenes.put(id, new Orden(campo(cuerpo, "type"), "created", campo(cuerpo, "external_reference"),
                campo(cuerpo, "total_amount")));
            responder(x, 201, json(id));
        } else if (!ordenes.containsKey(ruta[3])) {
            responder(x, 404, "{}");
        } else if (ruta.length == 5) {
            boolean anulable = List.of("created", "action_required").contains(ordenes.get(ruta[3]).estado());
            if (anulable) {
                ordenes.computeIfPresent(ruta[3], (id, o) -> o.con("canceled"));
            }
            responder(x, anulable ? 200 : 409, "{}");
        } else {
            responder(x, 200, json(ruta[3]));
        }
    }

    static String campo(String json, String nombre) {
        var m = Pattern.compile("\"" + nombre + "\":\"([^\"]*)\"").matcher(json);
        assertTrue(m.find(), nombre + " no está en " + json);
        return m.group(1);
    }

    static String json(String id) {
        Orden o = ordenes.get(id);
        return """
            {"id":"%s","type":"%s","status":"%s","external_reference":"%s","total_amount":"%s","otro":{"x":1},
             "checkout_url":"https://mp.test/pagar?order_id=%s","type_response":{"qr_data":"0002-qr-%s"}}
            """.formatted(id, o.tipo(), o.estado(), o.referencia(), o.total(), id, id);
    }

    static void responder(HttpExchange x, int estado, String cuerpo) throws java.io.IOException {
        byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(estado, bytes.length);
        x.getResponseBody().write(bytes);
        x.close();
    }

    @AfterAll
    static void apagar() {
        mp.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired ProductoRepository productos;
    @Autowired PedidoRepository pedidos;
    @Autowired ApplicationEvents eventos;
    @Autowired PagoService pagos;
    @Autowired AdminAuthService auth;
    Long productoId;

    @BeforeEach
    void preparar() {
        pedidos.deleteAll();
        ordenes.clear();
        creadas.clear();
        caido = false;
        Producto p = new Producto();
        p.setNombre("Ámbar");
        p.setPrecio(1500.5);
        productoId = productos.save(p).getId();
    }

    ResultActions comprar(String medio) throws Exception {
        return mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content("""
            {"tipoEntrega":"RETIRO_LOCAL","medioPago":"%s","carrito":[{"productoId":%d,"cantidad":2}],
             "cliente":{"nombre":"Ana","email":"ana@mail.com","telefono":"3515551234"}}
            """.formatted(medio, productoId)));
    }

    Pedido pedidoCon(String medio) throws Exception {
        comprar(medio).andExpect(status().isOk());
        return pedidos.findAll().get(0);
    }

    ResultActions pagar(Pedido pedido, String medio) throws Exception {
        return mvc.perform(post("/api/pagos/" + pedido.getCodigoPago()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"medio\":\"" + medio + "\"}"));
    }

    static String firmar(String datos) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("clave-webhook".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(datos.getBytes(StandardCharsets.UTF_8)));
    }

    ResultActions avisar(String ordenId) throws Exception {
        String ts = Long.toString(System.currentTimeMillis());
        String firma = "ts=" + ts + ",v1="
            + firmar("id:" + ordenId.toLowerCase() + ";request-id:req-1;ts:" + ts + ";");
        return mvc.perform(post("/api/webhooks/mercadopago").queryParam("data.id", ordenId).queryParam("type", "order")
            .header("x-signature", firma).header("x-request-id", "req-1")
            .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"order\"}"));
    }

    void mercadoPagoInforma(String ordenId, String estado) {
        ordenes.computeIfPresent(ordenId, (id, o) -> o.con(estado));
    }

    String estadoPago(Pedido pedido) {
        return pedidos.findById(pedido.getId()).orElseThrow().getEstadoPago();
    }

    void cargarStock(Integer cantidad) {
        Producto p = productos.findById(productoId).orElseThrow();
        p.setStock(cantidad);
        productos.save(p);
    }

    int stock() {
        return productos.findById(productoId).orElseThrow().getStock();
    }

    /** Hace de cuenta que el último intento de pago fue hace ese tiempo, y revisa las reservas. */
    void pasan(Pedido pedido, Duration tiempo) {
        Pedido p = pedidos.findById(pedido.getId()).orElseThrow();
        p.setFechaIntento(LocalDateTime.now().minus(tiempo));
        p.setReservaHasta(p.getFechaIntento().plusMinutes(30));
        pedidos.save(p);
        pagos.vencerReservas();
    }

    void pasaUnaHora(Pedido pedido) {
        pasan(pedido, Duration.ofHours(1));
    }

    ResultActions cambiarEstado(Pedido pedido, String estado) throws Exception {
        return mvc.perform(patch("/api/pedidos/" + pedido.getId() + "/estado")
            .header("Authorization", "Bearer " + auth.crearToken())
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"" + estado + "\"}"));
    }

    long avisosPorMail() {
        return eventos.stream(PedidoCreado.class).count();
    }

    @Test
    void checkoutProCobraElTotalYVuelveALaTienda() throws Exception {
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        assertEquals("PENDIENTE", pedido.getEstadoPago());
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isOk())
            .andExpect(jsonPath("$.checkoutUrl").value("https://mp.test/pagar?order_id=ORD1"))
            .andExpect(jsonPath("$.qr").isEmpty());

        String orden = creadas.get(0);
        assertTrue(orden.startsWith(pedido.getCodigoPago() + "-1 "), orden);
        assertTrue(orden.contains("\"total_amount\":\"3001.00\""), orden);
        assertTrue(orden.contains("\"unit_price\":\"1500.50\"") && orden.contains("\"quantity\":2"), orden);
        assertTrue(orden.contains("\"type\":\"online\"") && orden.contains("\"processing_mode\":\"manual\""), orden);
        assertTrue(orden.contains("\"success_url\":\"https://tienda.test/pago/" + pedido.getCodigoPago() + "\""), orden);
        assertTrue(campo(orden, "external_reference").length() <= 64);
        assertEquals(0, avisosPorMail(), "no se avisa hasta que el pago se acredite");
    }

    @Test
    void qrDevuelveElCodigoParaMostrar() throws Exception {
        Pedido pedido = pedidoCon("QR");
        pagar(pedido, "QR").andExpect(status().isOk())
            .andExpect(jsonPath("$.qr").value("0002-qr-ORD1"))
            .andExpect(jsonPath("$.checkoutUrl").isEmpty());
        String orden = creadas.get(0);
        assertTrue(orden.contains("\"external_pos_id\":\"CAJA001\"") && orden.contains("\"mode\":\"dynamic\""), orden);
        assertTrue(orden.contains("\"payments\":[{\"amount\":\"3001.00\"}]"), orden);
    }

    @Test
    void avisoFirmadoAcreditaYAvisaUnaSolaVez() throws Exception {
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "processed");
        avisar("ORD1").andExpect(status().isOk());
        avisar("ORD1").andExpect(status().isOk());
        Pedido pago = pedidos.findById(pedido.getId()).orElseThrow();
        assertEquals("APROBADO", pago.getEstadoPago());
        assertNotNull(pago.getFechaPago());
        assertEquals(1, avisosPorMail());
        assertTrue(eventos.stream(PedidoCreado.class).allMatch(PedidoCreado::pagado));
        pagar(pedido, "QR").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("Este pedido ya está pago."));
    }

    @Test
    void avisoConFirmaFalsaSeRechaza() throws Exception {
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "processed");
        String url = "/api/webhooks/mercadopago?type=order&data.id=ORD1";
        mvc.perform(post(url)).andExpect(status().isUnauthorized());
        mvc.perform(post(url).header("x-request-id", "req-1").header("x-signature", "ts=1,v1=" + "0".repeat(64)))
            .andExpect(status().isUnauthorized());
        // Una firma válida de otra orden tampoco sirve
        String ts = Long.toString(System.currentTimeMillis());
        mvc.perform(post(url).header("x-request-id", "req-1")
            .header("x-signature", "ts=" + ts + ",v1=" + firmar("id:ord2;request-id:req-1;ts:" + ts + ";")))
            .andExpect(status().isUnauthorized());
        assertEquals("PENDIENTE", estadoPago(pedido));
    }

    /** Mercado Pago documenta ts en segundos y en milisegundos, y reintenta durante días. */
    @ParameterizedTest
    @ValueSource(strings = {"1704908010", "1742505638683"})
    void aceptaAvisosFirmadosDeCualquierFecha(String ts) throws Exception {
        var cliente = new MercadoPagoClient("http://localhost", "token", "clave-webhook", "");
        String v1 = firmar("id:ord1;request-id:req-1;ts:" + ts + ";");
        assertTrue(cliente.firmaValida("ts=" + ts + ",v1=" + v1, "req-1", "ORD1"));
        assertFalse(cliente.firmaValida("ts=1" + ts + ",v1=" + v1, "req-1", "ORD1"));
    }

    @Test
    void sinClaveDeWebhookNoAceptaNingunAviso() throws Exception {
        var sinClave = new MercadoPagoClient("http://localhost", "token", "", "");
        assertFalse(sinClave.firmaValida("ts=1,v1=" + "0".repeat(64), "req-1", "ORD1"));
    }

    @Test
    void siElAvisoNoLlegaLaPaginaLoDescubre() throws Exception {
        Pedido pedido = pedidoCon("QR");
        pagar(pedido, "QR");
        mercadoPagoInforma("ORD1", "processed");
        mvc.perform(get("/api/pagos/" + pedido.getCodigoPago())).andExpect(status().isOk())
            .andExpect(jsonPath("$.estadoPago").value("APROBADO"))
            .andExpect(jsonPath("$.total").value(3001.0))
            .andExpect(jsonPath("$.clienteEmail").doesNotExist());
        assertEquals(1, avisosPorMail());
    }

    @Test
    void cambiarDeMedioAnulaLaOrdenAnterior() throws Exception {
        Pedido pedido = pedidoCon("QR");
        pagar(pedido, "QR").andExpect(status().isOk());
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isOk());
        assertEquals("canceled", ordenes.get("ORD1").estado());
        avisar("ORD1").andExpect(status().isOk());
        assertEquals("PENDIENTE", estadoPago(pedido), "el aviso de la orden vieja no cambia el pedido");
        mercadoPagoInforma("ORD2", "processed");
        avisar("ORD2");
        assertEquals("APROBADO", estadoPago(pedido));
    }

    @Test
    void siLaOrdenAnteriorYaSePagoNoCobraDeNuevo() throws Exception {
        Pedido pedido = pedidoCon("QR");
        pagar(pedido, "QR");
        mercadoPagoInforma("ORD1", "processed");
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("Este pedido ya está pago."));
        assertEquals(1, creadas.size());
        assertEquals("APROBADO", estadoPago(pedido));
        assertEquals(1, avisosPorMail());
    }

    @Test
    void siLaAnteriorSeEstaProcesandoHayQueEsperar() throws Exception {
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "processing");
        pagar(pedido, "QR").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("procesando")));
        assertEquals(1, creadas.size());
    }

    @Test
    void rechazadoSePuedeReintentarYLaDevolucionQuedaRegistrada() throws Exception {
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "failed");
        avisar("ORD1");
        assertEquals("RECHAZADO", estadoPago(pedido));
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isOk());
        assertEquals("PENDIENTE", estadoPago(pedido));
        mercadoPagoInforma("ORD2", "processed");
        avisar("ORD2");
        mercadoPagoInforma("ORD2", "refunded");
        avisar("ORD2");
        assertEquals("DEVUELTO", estadoPago(pedido));
        assertEquals(1, avisosPorMail());
    }

    @Test
    void qrVencidoSePuedeRenovarAunqueNoHayaLlegadoElAviso() throws Exception {
        Pedido pedido = pedidoCon("QR");
        pagar(pedido, "QR");
        mercadoPagoInforma("ORD1", "expired");
        pagar(pedido, "QR").andExpect(status().isOk()).andExpect(jsonPath("$.qr").value("0002-qr-ORD2"));
        assertEquals("PENDIENTE", estadoPago(pedido));
    }

    @Test
    void siElMontoNoCoincideNoSeMarcaPago() throws Exception {
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        ordenes.computeIfPresent("ORD1", (id, o) -> new Orden(o.tipo(), "processed", o.referencia(), "1.00"));
        avisar("ORD1").andExpect(status().isOk());
        assertEquals("PENDIENTE", estadoPago(pedido));
    }

    @Test
    void siMercadoPagoSeCaeElPedidoQuedaYSePuedeReintentar() throws Exception {
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        caido = true;
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isBadGateway()).andExpect(jsonPath("$.mensaje").isNotEmpty());
        mvc.perform(get("/api/pagos/" + pedido.getCodigoPago())).andExpect(status().isOk());
        caido = false;
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isOk());
    }

    @Test
    void siNoSePagaElStockVuelveUnaSolaVez() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isOk());
        assertEquals(0, stock());
        pagos.vencerReservas();
        assertEquals(0, stock(), "todavía está a tiempo de pagar");

        pasaUnaHora(pedido);
        assertEquals("VENCIDO", estadoPago(pedido));
        assertEquals("canceled", ordenes.get("ORD1").estado(), "no se tiene que poder pagar después");
        assertEquals(2, stock());

        pasaUnaHora(pedido);
        avisar("ORD1").andExpect(status().isOk());
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        assertEquals(2, stock());
    }

    @ParameterizedTest
    @ValueSource(strings = {"nunca abrió el pago", "failed", "expired"})
    void elStockVuelveSinImportarComoFalloElPago(String estado) throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("QR");
        if (!estado.startsWith("nunca")) {
            pagar(pedido, "QR");
            mercadoPagoInforma("ORD1", estado);
            avisar("ORD1");
            assertEquals(0, stock(), "se guarda un rato por si vuelve a intentar");
        }
        pasaUnaHora(pedido);
        assertEquals("VENCIDO", estadoPago(pedido));
        assertEquals(2, stock());
    }

    @Test
    void reintentarDespuesDeVencerDescuentaDeNuevo() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pasaUnaHora(pedido);
        assertEquals(2, stock());
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isOk());
        pagar(pedido, "QR").andExpect(status().isOk());
        assertEquals(0, stock());
        mercadoPagoInforma("ORD2", "processed");
        avisar("ORD2");
        assertEquals("APROBADO", estadoPago(pedido));
        assertEquals(0, stock());
    }

    @Test
    void siYaSeVendioAOtroNoDejaPagar() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pasaUnaHora(pedido);
        comprar("ACORDAR").andExpect(status().isOk());
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("No queda stock de Ámbar."));
        assertTrue(creadas.isEmpty(), "no se genera ningún cobro");
        assertEquals(0, stock());
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        assertEquals(0, stock(), "el stock es del otro pedido");
    }

    @Test
    void unCuponDeEfectivoMantieneLaReservaTresDias() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "action_required");
        pasan(pedido, Duration.ofDays(2));
        assertEquals(0, stock());
        assertEquals("action_required", ordenes.get("ORD1").estado());
        assertTrue(pedidos.findById(pedido.getId()).orElseThrow().getReservaHasta().isAfter(LocalDateTime.now()));
        pasan(pedido, Duration.ofDays(4));
        assertEquals("canceled", ordenes.get("ORD1").estado());
        assertEquals(2, stock());
    }

    @Test
    void siPagoJustoAntesDeVencerNoSeRepone() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "processed");
        pasaUnaHora(pedido);
        assertEquals("APROBADO", estadoPago(pedido));
        assertEquals(0, stock());
        assertEquals(1, avisosPorMail());
    }

    @Test
    void siMercadoPagoNoRespondeSeMantieneLaReserva() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        caido = true;
        pasaUnaHora(pedido);
        assertEquals(0, stock());
        caido = false;
        pasaUnaHora(pedido);
        assertEquals(2, stock());
    }

    @Test
    void unPagoTardioDescuentaOAvisaQueFaltaStock() throws Exception {
        cargarStock(2);
        Pedido conStock = pedidoCon("MERCADO_PAGO");
        pagar(conStock, "MERCADO_PAGO");
        pasaUnaHora(conStock);
        assertEquals(2, stock());
        mercadoPagoInforma("ORD1", "processed");
        avisar("ORD1");
        assertEquals(0, stock());
        assertNull(pedidos.findById(conStock.getId()).orElseThrow().getFaltaStock());

        pedidos.deleteAll();
        cargarStock(2);
        Pedido sinStock = pedidoCon("MERCADO_PAGO");
        pagar(sinStock, "MERCADO_PAGO");
        pasaUnaHora(sinStock);
        cargarStock(1);
        mercadoPagoInforma("ORD2", "processed");
        avisar("ORD2");
        assertEquals("APROBADO", estadoPago(sinStock), "el cobro existe: hay que registrarlo igual");
        assertTrue(pedidos.findById(sinStock.getId()).orElseThrow().getFaltaStock());
        assertEquals(List.of(false, true), eventos.stream(PedidoCreado.class).map(PedidoCreado::faltaStock).toList());
        assertEquals(1, stock());
    }

    @Test
    void laDevolucionReponeUnaSolaVez() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "processed");
        avisar("ORD1");
        assertEquals(0, stock());
        mercadoPagoInforma("ORD1", "refunded");
        avisar("ORD1");
        avisar("ORD1");
        assertEquals("DEVUELTO", estadoPago(pedido));
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        assertEquals(2, stock());
    }

    @Test
    void devolverUnPedidoEntregadoNoRepone() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "processed");
        avisar("ORD1");
        cambiarEstado(pedido, "ENTREGADO").andExpect(status().isOk());
        mercadoPagoInforma("ORD1", "refunded");
        avisar("ORD1");
        assertEquals("DEVUELTO", estadoPago(pedido));
        assertEquals(0, stock());
    }

    @Test
    void cancelarAnulaElPagoPendiente() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        mercadoPagoInforma("ORD1", "processing");
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString("procesando")));
        assertEquals(0, stock());

        mercadoPagoInforma("ORD1", "created");
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADO"));
        assertEquals("canceled", ordenes.get("ORD1").estado());
        assertEquals(2, stock());
        pagar(pedido, "MERCADO_PAGO").andExpect(status().isBadRequest());
        assertEquals(2, stock());
    }

    @Test
    void sePuedeCancelarAunqueMercadoPagoNoResponda() throws Exception {
        cargarStock(2);
        Pedido pedido = pedidoCon("MERCADO_PAGO");
        pagar(pedido, "MERCADO_PAGO");
        caido = true;
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        assertEquals(2, stock());
        // Si igual lo pagan, se avisa y no se descuenta un pedido cancelado
        caido = false;
        mercadoPagoInforma("ORD1", "processed");
        avisar("ORD1");
        assertTrue(pedidos.findById(pedido.getId()).orElseThrow().getFaltaStock());
        assertEquals(2, stock());
    }

    @Test
    void acordarSigueFuncionandoComoAntes() throws Exception {
        comprar("ACORDAR").andExpect(status().isOk()).andExpect(jsonPath("$.codigoPago").isEmpty());
        assertEquals(1, avisosPorMail());
        assertTrue(creadas.isEmpty());
    }

    @Test
    void mediosYCodigosInexistentes() throws Exception {
        mvc.perform(get("/api/pagos/medios")).andExpect(jsonPath("$.mercadoPago").value(true))
            .andExpect(jsonPath("$.qr").value(true));
        comprar("BITCOIN").andExpect(status().isBadRequest());
        mvc.perform(get("/api/pagos/no-existe")).andExpect(status().isNotFound());
    }
}
