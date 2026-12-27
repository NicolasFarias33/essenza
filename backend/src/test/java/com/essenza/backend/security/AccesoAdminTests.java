package com.essenza.backend.security;

import com.essenza.backend.controller.AdminController;
import com.essenza.backend.model.Pedido;
import com.essenza.backend.repository.ProductoRepository;
import com.essenza.backend.service.CloudinaryService;
import com.essenza.backend.service.PagoService;
import com.essenza.backend.service.PedidoService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** No usa la base de datos ni Cloudinary: están simulados. */
@WebMvcTest(properties = "admin.password=clave-de-prueba")
@Import({AdminAuthService.class, AdminInterceptor.class, WebConfig.class, LimitadorPeticiones.class, IpCliente.class})
class AccesoAdminTests {

    @Autowired MockMvc mvc;
    @Autowired AdminAuthService auth;
    @MockitoBean ProductoRepository productos;
    @MockitoBean CloudinaryService cloudinary;
    @MockitoBean PedidoService pedidos;
    @MockitoBean PagoService pagos;

    @ParameterizedTest
    @CsvSource({
        "GET,/api/pedidos", "PATCH,/api/pedidos/1/estado",
        "POST,/api/productos", "PUT,/api/productos/1", "DELETE,/api/productos/1",
        "POST,/api/productos/1/imagen"
    })
    void sinSesionRechaza(String metodo, String ruta) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(metodo), ruta).header("Origin", "https://tienda.test"))
            .andExpect(status().isUnauthorized());
        verifyNoInteractions(productos, pedidos, cloudinary);
    }

    @Test
    void headTampocoEsquivaLaSesion() throws Exception {
        mvc.perform(head("/api/pedidos")).andExpect(status().isUnauthorized());
    }

    @Test
    void loPublicoSigueAbierto() throws Exception {
        when(pedidos.crearPedido(any())).thenReturn(pedidoMinimal());
        mvc.perform(get("/api/productos")).andExpect(status().isOk());
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        mvc.perform(head("/api/health")).andExpect(status().isOk());
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
            .content("{\"tipoEntrega\":\"RETIRO_LOCAL\",\"carrito\":[]}")).andExpect(status().isOk());
    }

    @Test
    void unaRutaDesconocidaSigueSiendo404() throws Exception {
        mvc.perform(get("/api/ruta-inexistente")).andExpect(status().isNotFound());
    }

    @Test
    void conSesionPermite() throws Exception {
        when(pedidos.listarPedidos()).thenReturn(List.of());
        String bearer = "Bearer " + auth.crearToken();
        mvc.perform(get("/api/pedidos").header("Authorization", bearer)).andExpect(status().isOk());
        mvc.perform(delete("/api/productos/1").header("Authorization", bearer)).andExpect(status().isOk());
        verify(productos).deleteById(1L);
    }

    @Test
    void laCookieDeSesionTambienDaAcceso() throws Exception {
        when(pedidos.listarPedidos()).thenReturn(List.of());
        mvc.perform(get("/api/pedidos")
                .cookie(new Cookie(AdminInterceptor.COOKIE_SESION, auth.crearToken())))
            .andExpect(status().isOk());
    }

    @Test
    void laCookieParaEscribirSinElHeaderAntiCSrfSeRechaza() throws Exception {
        mvc.perform(delete("/api/productos/1")
                .cookie(new Cookie(AdminInterceptor.COOKIE_SESION, auth.crearToken())))
            .andExpect(status().isForbidden());
        verifyNoInteractions(productos);
    }

    @Test
    void laCookieConElHeaderAntiCSrfPermiteEscribir() throws Exception {
        mvc.perform(delete("/api/productos/1")
                .cookie(new Cookie(AdminInterceptor.COOKIE_SESION, auth.crearToken()))
                .header("X-Essenza-Admin", "1"))
            .andExpect(status().isOk());
        verify(productos).deleteById(1L);
    }

    @Test
    void unaCookieFalsaNoDaAcceso() throws Exception {
        mvc.perform(get("/api/pedidos")
                .cookie(new Cookie(AdminInterceptor.COOKIE_SESION, "123.falsa")))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void unProductoConPrecioNegativoSeRechazaSinGuardar() throws Exception {
        mvc.perform(multipart("/api/productos").param("nombre", "Perfume").param("precio", "-1")
                .header("Authorization", "Bearer " + auth.crearToken()))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(productos, cloudinary);
    }

    @Test
    void otraWebNoPuedeUsarLaApiDesdeElNavegador() throws Exception {
        // Sin este permiso en la respuesta, el navegador no manda el pedido ni deja leer lo que vuelve
        mvc.perform(options("/api/pedidos").header("Origin", "https://otra.test")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type"))
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(get("/api/productos").header("Origin", "https://otra.test"))
            .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void nadaQuedaGuardadoEnElCdn() throws Exception {
        mvc.perform(get("/api/productos")).andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void cerrarSesionAnulaElToken() throws Exception {
        when(pedidos.listarPedidos()).thenReturn(List.of());
        String token = auth.crearToken(Instant.now().plusSeconds(100));
        String otraSesion = auth.crearToken(Instant.now().plusSeconds(200));
        Cookie cookie = new Cookie(AdminInterceptor.COOKIE_SESION, token);
        mvc.perform(get("/api/pedidos").cookie(cookie)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/logout").cookie(cookie)).andExpect(status().isOk())
            .andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        mvc.perform(get("/api/pedidos").cookie(cookie)).andExpect(status().isUnauthorized());
        assertTrue(auth.tokenValido(otraSesion));
        mvc.perform(post("/api/admin/logout")).andExpect(status().isOk());
    }

    @Test
    void lasSolicitudesMalArmadasNoSonErroresInternos() throws Exception {
        String bearer = "Bearer " + auth.crearToken();
        mvc.perform(delete("/api/health")).andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/api/productos/abc").header("Authorization", bearer)).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/productos/1/imagen").header("Authorization", bearer))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/login").contentType(MediaType.TEXT_PLAIN).content("hola"))
            .andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart("/api/productos/1/imagen").file("imagen", new byte[]{1}).header("Authorization", bearer))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.mensaje").value("Ese producto ya no existe."));
    }

    @Test
    void unErrorInesperadoNoMuestraElDetalle() throws Exception {
        when(productos.findAll()).thenThrow(new IllegalArgumentException("detalle interno"));
        mvc.perform(get("/api/productos")).andExpect(status().isInternalServerError())
            .andExpect(content().string(not(containsString("detalle interno"))));
    }

    @Test
    void explicaQueDatoDelProductoEstaMal() throws Exception {
        mvc.perform(put("/api/productos/1").header("Authorization", "Bearer " + auth.crearToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Perfume\",\"precio\":10,\"descripcion\":\"" + "a".repeat(256) + "\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("La descripción no puede tener más de 255 caracteres."));
        mvc.perform(multipart("/api/productos").param("nombre", "Perfume").param("precio", "mucho")
                .header("Authorization", "Bearer " + auth.crearToken()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("Los datos enviados no son válidos."));
        verifyNoInteractions(productos, cloudinary);
    }

    @Test
    void tokensVencidosOAdulteradosNoSirven() throws Exception {
        String vencido = auth.crearToken(Instant.now().minusSeconds(5));
        String firma = vencido.substring(vencido.indexOf('.'));
        assertFalse(auth.tokenValido(vencido));
        assertFalse(auth.tokenValido("9999999999" + firma));
        assertFalse(auth.tokenValido("null"));
        assertFalse(auth.tokenValido(""));
        assertFalse(new AdminAuthService("otra-clave-distinta").tokenValido(auth.crearToken()));
    }

    @Test
    void noArrancaSinPassword() {
        assertThrows(IllegalStateException.class, () -> new AdminAuthService(" "));
        assertThrows(IllegalStateException.class, () -> new AdminAuthService("corta"));
    }

    @Test
    @DirtiesContext
    void loginValidaYLimitaIntentos() throws Exception {
        login("clave-de-prueba").andExpect(status().isOk())
            .andExpect(header().string("Set-Cookie", containsString("essenza_admin_token=")))
            .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
            .andExpect(header().string("Set-Cookie", containsString("SameSite=Strict")))
            .andExpect(header().string("Set-Cookie", not(containsString("Secure"))))
            .andExpect(jsonPath("$.autenticado").value("true"));
        for (int i = 0; i < AdminController.MAX_FALLOS_POR_IP; i++) {
            login("incorrecta").andExpect(status().isUnauthorized());
        }
        login("clave-de-prueba").andExpect(status().isTooManyRequests());
        // Quien prueba claves desde otra conexión no deja afuera al dueño
        mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON)
                .header("CF-Connecting-IP", "200.1.1.1").header("X-Forwarded-Proto", "https,https")
                .content("{\"password\":\"clave-de-prueba\"}"))
            .andExpect(status().isOk())
            .andExpect(header().string("Set-Cookie", containsString("Secure")));
    }

    private org.springframework.test.web.servlet.ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"password\":\"" + password + "\"}"));
    }

    private static Pedido pedidoMinimal() {
        Pedido pedido = new Pedido();
        pedido.setId(1L);
        pedido.setTotal(100.0);
        pedido.setEstado("PENDIENTE");
        pedido.setTipoEntrega("RETIRO_LOCAL");
        return pedido;
    }
}