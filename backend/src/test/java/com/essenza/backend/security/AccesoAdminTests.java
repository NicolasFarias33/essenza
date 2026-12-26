package com.essenza.backend.security;

import com.essenza.backend.repository.ProductoRepository;
import com.essenza.backend.service.CloudinaryService;
import com.essenza.backend.service.PagoService;
import com.essenza.backend.service.PedidoService;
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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** No usa la base de datos ni Cloudinary: están simulados. */
@WebMvcTest(properties = "admin.password=clave-de-prueba")
@Import({AdminAuthService.class, AdminInterceptor.class, WebConfig.class})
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
            .andExpect(status().isUnauthorized())
            .andExpect(header().string("Access-Control-Allow-Origin", "*"));
        verifyNoInteractions(productos, pedidos, cloudinary);
    }

    @Test
    void headTampocoEsquivaLaSesion() throws Exception {
        mvc.perform(head("/api/pedidos")).andExpect(status().isUnauthorized());
    }

    @Test
    void loPublicoSigueAbierto() throws Exception {
        mvc.perform(get("/api/productos")).andExpect(status().isOk());
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        mvc.perform(head("/api/health")).andExpect(status().isOk());
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
            .content("{\"tipoEntrega\":\"RETIRO_LOCAL\",\"carrito\":[]}")).andExpect(status().isOk());
    }

    @Test
    void conSesionPermite() throws Exception {
        String bearer = "Bearer " + auth.crearToken();
        mvc.perform(get("/api/pedidos").header("Authorization", bearer)).andExpect(status().isOk());
        mvc.perform(delete("/api/productos/1").header("Authorization", bearer)).andExpect(status().isOk());
        verify(productos).deleteById(1L);
    }

    @Test
    void elNavegadorPuedeMandarElToken() throws Exception {
        mvc.perform(options("/api/productos/1").header("Origin", "https://tienda.test")
                .header("Access-Control-Request-Method", "DELETE")
                .header("Access-Control-Request-Headers", "authorization"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Headers", "authorization"));
    }

    @Test
    void tokensVencidosOAdulteradosNoSirven() throws Exception {
        String vencido = auth.crearToken(Instant.now().minusSeconds(5));
        String firma = vencido.substring(vencido.indexOf('.'));
        assertFalse(auth.tokenValido(vencido));
        assertFalse(auth.tokenValido("9999999999" + firma));
        assertFalse(auth.tokenValido("null"));
        assertFalse(auth.tokenValido(""));
        assertFalse(new AdminAuthService("otra-clave").tokenValido(auth.crearToken()));
    }

    @Test
    void noArrancaSinPassword() {
        assertThrows(IllegalStateException.class, () -> new AdminAuthService(" "));
    }

    @Test
    @DirtiesContext
    void loginValidaYLimitaIntentos() throws Exception {
        login("clave-de-prueba").andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        for (int i = 0; i < AdminAuthService.MAX_FALLOS; i++) {
            login("incorrecta").andExpect(status().isUnauthorized());
        }
        login("clave-de-prueba").andExpect(status().isTooManyRequests());
    }

    private org.springframework.test.web.servlet.ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON)
            .content("{\"password\":\"" + password + "\"}"));
    }
}
