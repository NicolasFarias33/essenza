package com.essenza.backend.service;

import com.cloudinary.Cloudinary;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Con un Cloudinary simulado: nunca sube nada al real. */
class CloudinaryServiceTests {

    private final MockMultipartFile foto = new MockMultipartFile("imagen", "foto.jpg", "image/jpeg", new byte[]{1, 2, 3});
    private final CloudinaryService servicio = new CloudinaryService("prueba", "clave", "secreto");
    private HttpServer servidor;
    private int codigo;
    private String respuesta;

    @BeforeEach
    void simular() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/", intercambio -> {
            intercambio.getRequestBody().readAllBytes();
            byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(codigo, cuerpo.length);
            intercambio.getResponseBody().write(cuerpo);
            intercambio.close();
        });
        servidor.start();
        Cloudinary cloudinary = (Cloudinary) ReflectionTestUtils.getField(servicio, "cloudinary");
        cloudinary.config.uploadPrefix = "http://localhost:" + servidor.getAddress().getPort();
    }

    @AfterEach
    void apagar() {
        servidor.stop(0);
    }

    @Test
    void devuelveLaDireccionDeLaFoto() {
        codigo = 200;
        respuesta = "{\"secure_url\":\"https://res.cloudinary.com/prueba/foto.jpg\"}";
        assertEquals("https://res.cloudinary.com/prueba/foto.jpg", servicio.subirImagen(foto));
    }

    @Test
    void siRechazanLaClaveLoExplica() {
        codigo = 401;
        respuesta = "{\"error\":{\"message\":\"Invalid Signature abc123\"}}";
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> servicio.subirImagen(foto));
        assertEquals(502, error.getStatusCode().value());
        assertTrue(error.getReason().contains("CLOUDINARY_API_SECRET"));
        assertFalse(error.getReason().contains("abc123"));
    }

    @Test
    void siNoHayConexionPideReintentar() {
        servidor.stop(0);
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> servicio.subirImagen(foto));
        assertTrue(error.getReason().contains("Probá de nuevo"));
    }
}
