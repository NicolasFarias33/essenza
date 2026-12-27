package com.essenza.backend.service;

import com.essenza.backend.model.Producto;
import com.essenza.backend.repository.ClienteRepository;
import com.essenza.backend.repository.PedidoRepository;
import com.essenza.backend.repository.ProductoRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Recorre la compra completa con una base en memoria y un Brevo simulado. */
@SpringBootTest(properties = "brevo.api_key=clave-falsa")
@AutoConfigureMockMvc
class PedidoTests {

    static final BlockingQueue<String> mails = new LinkedBlockingQueue<>();
    static volatile int respuestaBrevo = 201;
    static HttpServer brevo;

    @DynamicPropertySource
    static void brevoSimulado(DynamicPropertyRegistry registro) throws Exception {
        brevo = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        brevo.createContext("/v3/smtp/email", intercambio -> {
            String cuerpo = new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            mails.add(intercambio.getRequestHeaders().getFirst("api-key") + " " + cuerpo);
            intercambio.sendResponseHeaders(respuestaBrevo, -1);
            intercambio.close();
        });
        brevo.start();
        registro.add("brevo.url", () -> "http://localhost:" + brevo.getAddress().getPort());
    }

    @AfterAll
    static void apagar() {
        brevo.stop(0);
    }

    @Autowired MockMvc mvc;
    @Autowired ProductoRepository productos;
    @Autowired PedidoRepository pedidos;
    @Autowired ClienteRepository clientes;
    Long productoId;

    @BeforeEach
    void preparar() {
        pedidos.deleteAll();
        clientes.deleteAll();
        mails.clear();
        respuestaBrevo = 201;
        Producto p = new Producto();
        p.setNombre("Ámbar <b>");
        p.setPrecio(1500.0);
        productoId = productos.save(p).getId();
    }

    ResultActions comprar(String entrega, String nombre, String email, String tel, String domicilio, int cantidad)
            throws Exception {
        return mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content("""
            {"tipoEntrega":"%s","carrito":[{"productoId":%d,"cantidad":%d}],
             "cliente":{"nombre":"%s","email":"%s","telefono":"%s","domicilio":"%s"}}
            """.formatted(entrega, productoId, cantidad, nombre, email, tel, domicilio)));
    }

    /** Se envían en segundo plano: ignora los que quedaron de otra prueba. */
    static String esperarMail(String contiene) throws InterruptedException {
        String mail;
        while ((mail = mails.poll(10, TimeUnit.SECONDS)) != null) {
            if (mail.contains(contiene)) {
                return mail;
            }
        }
        return fail("No llegó ningún mail con " + contiene);
    }

    @Test
    void envioGuardaClienteYAvisaALosDos() throws Exception {
        comprar("ENVIO_DOMICILIO", "Ana Pérez", "Ana@Mail.com", "351 555-1234", "Colón 123, Córdoba", 2)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(3000.0))
            .andExpect(jsonPath("$.clienteEmail").value("ana@mail.com"))
            .andExpect(jsonPath("$.domicilioEnvio").value("Colón 123, Córdoba"))
            .andExpect(jsonPath("$.cliente").doesNotExist());
        assertEquals("Colón 123, Córdoba", clientes.findByEmail("ana@mail.com").orElseThrow().getDomicilio());

        String admin = esperarMail("\"replyTo\":{\"email\":\"ana@mail.com\"}");
        String cliente = esperarMail("\"to\":[{\"email\":\"ana@mail.com\"}]");
        assertTrue(admin.startsWith("clave-falsa "));
        assertTrue(admin.contains("\"to\":[{\"email\":\"admin@prueba.test\"}]"), admin);
        assertTrue(admin.contains("Colón 123, Córdoba") && admin.contains("351 555-1234"), admin);
        assertTrue(cliente.contains("\"to\":[{\"email\":\"ana@mail.com\"}]"), cliente);
        assertTrue(cliente.contains("$3.000"), cliente);
        assertFalse(cliente.contains("Ámbar <b>"), "el texto tiene que ir escapado");
    }

    @Test
    void retiroNoPideDomicilioYNoDuplicaElCliente() throws Exception {
        comprar("ENVIO_DOMICILIO", "Beto", "beto@mail.com", "3515551234", "Colón 123", 1).andExpect(status().isOk());
        comprar("RETIRO_LOCAL", "Beto Ruiz", "BETO@mail.com", "3515559999", "", 1)
            .andExpect(status().isOk()).andExpect(jsonPath("$.domicilioEnvio").isEmpty());
        assertEquals(1, clientes.count());
        var cliente = clientes.findByEmail("beto@mail.com").orElseThrow();
        // El cliente ya existía: sus datos de la primera compra no se pisan
        assertEquals("Beto", cliente.getNombre());
        assertEquals("Colón 123", cliente.getDomicilio());
        assertEquals(List.of("Beto", "Beto Ruiz"),
            pedidos.findAll().stream().map(p -> p.getClienteNombre()).sorted().toList());
    }

    @ParameterizedTest
    @CsvSource({
        "ENVIO_DOMICILIO,Ana,ana@mail.com,3515551234,'',1,domicilio",
        "RETIRO_LOCAL,'',ana@mail.com,3515551234,'',1,nombre",
        "RETIRO_LOCAL,Ana,ana-mail,3515551234,'',1,mail",
        "RETIRO_LOCAL,Ana,ana@mail.com,12,'',1,celular",
        "RETIRO_LOCAL,Ana,ana@mail.com,3515551234,'',-3,cantidades",
        "OTRO,Ana,ana@mail.com,3515551234,'',1,entrega"
    })
    void datosInvalidosSeRechazan(String entrega, String nombre, String email, String tel, String domicilio,
                                  int cantidad, String esperado) throws Exception {
        comprar(entrega, nombre, email, tel, domicilio, cantidad)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.containsString(esperado)));
        assertEquals(0, pedidos.count());
        assertEquals(0, clientes.count());
    }

    @Test
    void siFallaElMailElPedidoQuedaIgual() throws Exception {
        respuestaBrevo = 500;
        comprar("RETIRO_LOCAL", "Caro", "caro@mail.com", "3515551234", "", 1).andExpect(status().isOk());
        esperarMail("\"replyTo\":{\"email\":\"caro@mail.com\"}");
        esperarMail("\"to\":[{\"email\":\"caro@mail.com\"}]");
        assertEquals(1, pedidos.count());
    }

    @Test
    void limitaLosMailsALaMismaCasilla() {
        var servicio = new NotificacionService("http://localhost", "x", "a@b.test", "c@d.test");
        for (int i = 0; i < NotificacionService.MAX_MAILS_POR_HORA; i++) {
            assertTrue(servicio.puedeRecibir("x@y.test"));
        }
        assertFalse(servicio.puedeRecibir("x@y.test"));
        assertTrue(servicio.puedeRecibir("otro@y.test"));
    }
}
