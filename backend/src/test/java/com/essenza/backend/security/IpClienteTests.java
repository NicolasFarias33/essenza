package com.essenza.backend.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

class IpClienteTests {

    private final IpCliente ipCliente = new IpCliente("clave-del-proxy");

    private static MockHttpServletRequest pedido(String... headers) {
        MockHttpServletRequest pedido = new MockHttpServletRequest();
        pedido.setRemoteAddr("10.0.0.1");
        for (int i = 0; i < headers.length; i += 2) {
            pedido.addHeader(headers[i], headers[i + 1]);
        }
        return pedido;
    }

    @Test
    void porVercelEsLaPrimeraDeLaLista() {
        assertEquals("200.1.1.1", ipCliente.de(pedido("X-Proxy-Secret", "clave-del-proxy",
            "X-Forwarded-For", "200.1.1.1, 76.76.21.21", "CF-Connecting-IP", "76.76.21.21")));
    }

    @Test
    void directoARenderNoSeLeCreeAlHeaderInventado() {
        assertEquals("190.2.2.2", ipCliente.de(pedido("X-Forwarded-For", "1.2.3.4, 190.2.2.2",
            "CF-Connecting-IP", "190.2.2.2")));
        assertEquals("190.2.2.2", ipCliente.de(pedido("X-Proxy-Secret", "$PROXY_SECRET",
            "X-Forwarded-For", "1.2.3.4", "CF-Connecting-IP", "190.2.2.2")));
    }

    @Test
    void sinProxiesEsLaDeLaConexion() {
        assertEquals("10.0.0.1", ipCliente.de(pedido()));
    }

    /** Si falta configurar la clave, es mejor un límite esquivable que uno solo para todos los clientes. */
    @Test
    void sinClaveConfiguradaUsaLaListaIgual() {
        assertEquals("200.1.1.1", new IpCliente("").de(pedido("X-Forwarded-For", "200.1.1.1, 76.76.21.21",
            "CF-Connecting-IP", "76.76.21.21")));
    }

    @Test
    void lasDireccionesIpv6DeUnaMismaRedCuentanJuntas() {
        String una = ipCliente.de(pedido("CF-Connecting-IP", "2800:810:1:2::1"));
        assertEquals(una, ipCliente.de(pedido("CF-Connecting-IP", "2800:810:1:2:aaaa:bbbb:cccc:dddd")));
        assertNotEquals(una, ipCliente.de(pedido("CF-Connecting-IP", "2800:810:1:3::1")));
        assertEquals("a:b", ipCliente.de(pedido("CF-Connecting-IP", "a:b")));
    }
}
