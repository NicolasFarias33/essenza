package com.essenza.backend.service;

import com.essenza.backend.model.Pedido;
import com.essenza.backend.model.Producto;
import com.essenza.backend.repository.ClienteRepository;
import com.essenza.backend.repository.PedidoRepository;
import com.essenza.backend.repository.ProductoRepository;
import com.essenza.backend.security.AdminAuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Stock en la compra, la cancelación y el panel. Lo que depende del pago online está en PagoTests. */
@SpringBootTest
@AutoConfigureMockMvc
class StockTests {

    @Autowired MockMvc mvc;
    @Autowired ProductoRepository productos;
    @Autowired PedidoRepository pedidos;
    @Autowired ClienteRepository clientes;
    @Autowired AdminAuthService auth;
    @MockitoBean CloudinaryService cloudinary;

    @BeforeEach
    void preparar() {
        pedidos.deleteAll();
        clientes.deleteAll();
        productos.deleteAll();
    }

    Long producto(String nombre, Integer stock) {
        Producto p = new Producto();
        p.setNombre(nombre);
        p.setPrecio(1000.0);
        p.setStock(stock);
        return productos.save(p).getId();
    }

    Integer stock(Long id) {
        return productos.findById(id).orElseThrow().getStock();
    }

    static String renglon(Long productoId, int cantidad) {
        return "{\"productoId\":%d,\"cantidad\":%d}".formatted(productoId, cantidad);
    }

    ResultActions comprar(String email, String... renglones) throws Exception {
        return mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content("""
            {"tipoEntrega":"RETIRO_LOCAL","carrito":[%s],
             "cliente":{"nombre":"Ana","email":"%s","telefono":"3515551234"}}
            """.formatted(String.join(",", renglones), email)));
    }

    Pedido pedidoDe(String... renglones) throws Exception {
        comprar("ana@mail.com", renglones).andExpect(status().isOk());
        return pedidos.findAll().get(0);
    }

    ResultActions cambiarEstado(Pedido pedido, String estado) throws Exception {
        return mvc.perform(patch("/api/pedidos/" + pedido.getId() + "/estado")
            .header("Authorization", "Bearer " + auth.crearToken())
            .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"" + estado + "\"}"));
    }

    ResultActions editar(Long id, String stock, String stockAnterior) throws Exception {
        return mvc.perform(put("/api/productos/" + id).header("Authorization", "Bearer " + auth.crearToken())
            .contentType(MediaType.APPLICATION_JSON).content("""
                {"nombre":"Editado","categoria":"Textil","descripcion":"d","precio":900,"stock":%s,"stockAnterior":%s}
                """.formatted(stock, stockAnterior)));
    }

    /** Hace todas las llamadas a la vez y devuelve los códigos de respuesta. */
    static List<Integer> aLaVez(List<Callable<ResultActions>> llamadas) throws Exception {
        CyclicBarrier largada = new CyclicBarrier(llamadas.size());
        ExecutorService hilos = Executors.newFixedThreadPool(llamadas.size());
        try {
            List<Future<Integer>> respuestas = new ArrayList<>();
            for (var llamada : llamadas) {
                respuestas.add(hilos.submit(() -> {
                    largada.await();
                    return llamada.call().andReturn().getResponse().getStatus();
                }));
            }
            List<Integer> estados = new ArrayList<>();
            for (var respuesta : respuestas) {
                estados.add(respuesta.get());
            }
            return estados.stream().sorted().toList();
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void noVendeMasDeLoQueHay() throws Exception {
        Long id = producto("Ámbar", 2);
        comprar("ana@mail.com", renglon(id, 3)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("Solo quedan 2 unidades de Ámbar."));
        assertEquals(2, stock(id));
        assertEquals(0, pedidos.count());
        assertEquals(0, clientes.count());

        comprar("ana@mail.com", renglon(id, 2)).andExpect(status().isOk());
        assertEquals(0, stock(id));
        comprar("ana@mail.com", renglon(id, 1)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.mensaje").value("No queda stock de Ámbar."));
    }

    @Test
    void sinStockCargadoSeVendeSinLimite() throws Exception {
        Long id = producto("Ámbar", null);
        cambiarEstado(pedidoDe(renglon(id, 50)), "CANCELADO").andExpect(status().isOk());
        assertNull(stock(id));
    }

    @Test
    void siFaltaUnProductoNoDescuentaLosDemas() throws Exception {
        Long primero = producto("Ámbar", 5);
        Long agotado = producto("Cedro", 0);
        Long ultimo = producto("Lino", 5);
        comprar("ana@mail.com", renglon(ultimo, 1), renglon(agotado, 1), renglon(primero, 1))
            .andExpect(status().isBadRequest());
        assertEquals(List.of(5, 0, 5), List.of(stock(primero), stock(agotado), stock(ultimo)));
        // El mismo producto en dos renglones se suma
        comprar("ana@mail.com", renglon(primero, 3), renglon(primero, 3)).andExpect(status().isBadRequest());
        assertEquals(5, stock(primero));
    }

    @Test
    void comprasSimultaneasNoVendenLaMismaUnidad() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            preparar();
            Long ultimo = producto("Ámbar", 1);
            assertEquals(List.of(200, 400), aLaVez(List.of(
                () -> comprar("ana@mail.com", renglon(ultimo, 1)),
                () -> comprar("beto@mail.com", renglon(ultimo, 1)))));
            assertEquals(0, stock(ultimo));
            assertEquals(1, pedidos.count());
        }

        // Muchos a la vez, con los productos en distinto orden
        preparar();
        Long a = producto("Ámbar", 3);
        Long b = producto("Cedro", 5);
        List<Integer> estados = aLaVez(IntStream.range(0, 8).<Callable<ResultActions>>mapToObj(i -> () ->
            i % 2 == 0 ? comprar("c" + i + "@mail.com", renglon(a, 1), renglon(b, 1))
                : comprar("c" + i + "@mail.com", renglon(b, 1), renglon(a, 1))).toList());
        assertEquals(List.of(200, 200, 200, 400, 400, 400, 400, 400), estados);
        assertEquals(0, stock(a));
        assertEquals(2, stock(b));
    }

    @Test
    void cancelarReponeUnaSolaVez() throws Exception {
        Long id = producto("Ámbar", 5);
        Pedido pedido = pedidoDe(renglon(id, 3));
        assertEquals(2, stock(id));
        assertEquals(List.of(200, 400, 400, 400), aLaVez(Collections.nCopies(4,
            () -> cambiarEstado(pedido, "CANCELADO"))));
        assertEquals(5, stock(id));
        cambiarEstado(pedido, "ENTREGADO").andExpect(status().isBadRequest());
        assertEquals(5, stock(id));
    }

    @Test
    void entregarNoRepone() throws Exception {
        Long id = producto("Ámbar", 5);
        Pedido pedido = pedidoDe(renglon(id, 3));
        cambiarEstado(pedido, "ENTREGADO").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ENTREGADO"));
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isBadRequest());
        cambiarEstado(pedido, "OTRO").andExpect(status().isBadRequest());
        assertEquals(2, stock(id));
    }

    @Test
    void cancelarNoReponeLoQueNoSeDesconto() throws Exception {
        Long id = producto("Ámbar", null);
        Pedido pedido = pedidoDe(renglon(id, 3));
        editar(id, "10", "null").andExpect(status().isOk());
        cambiarEstado(pedido, "CANCELADO").andExpect(status().isOk());
        assertEquals(10, stock(id));

        // Los pedidos anteriores al control de stock no tienen la marca
        pedidos.deleteAll();
        Pedido viejo = pedidoDe(renglon(id, 1));
        viejo = pedidos.findById(viejo.getId()).orElseThrow();
        viejo.setStockDescontado(null);
        pedidos.save(viejo);
        cambiarEstado(viejo, "CANCELADO").andExpect(status().isOk());
        assertEquals(9, stock(id));
    }

    @Test
    void editarUnProductoNoPisaLasVentas() throws Exception {
        Long id = producto("Ámbar", 5);
        // El panel se abrió con 5 y, mientras tanto, se vendió una unidad
        comprar("ana@mail.com", renglon(id, 1)).andExpect(status().isOk());
        editar(id, "5", "5").andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Editado"));
        assertEquals(4, stock(id));
        editar(id, "15", "5").andExpect(status().isConflict())
            .andExpect(jsonPath("$.mensaje").value("El stock cambió mientras editabas: ahora es 4. Revisalo y guardá de nuevo."));
        assertEquals(4, stock(id));
        editar(id, "14", "4").andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(14));
        editar(id, "-1", "14").andExpect(status().isBadRequest());
        assertEquals(14, stock(id));
        editar(id, "null", "14").andExpect(status().isOk());
        assertNull(stock(id));
        editar(-1L, "3", "2").andExpect(status().isNotFound());
    }

    @Test
    void unaVentaMientrasSeSubeLaFotoNoSePierde() throws Exception {
        Long id = producto("Ámbar", 5);
        when(cloudinary.subirImagen(any())).thenAnswer(subida -> {
            CompletableFuture.runAsync(() -> assertDoesNotThrow(
                () -> comprar("ana@mail.com", renglon(id, 2)).andExpect(status().isOk()))).join();
            return "https://fotos.test/1.jpg";
        });
        mvc.perform(multipart("/api/productos/" + id + "/imagen").file("imagen", new byte[]{1})
            .header("Authorization", "Bearer " + auth.crearToken())).andExpect(status().isOk());
        assertEquals("https://fotos.test/1.jpg", productos.findById(id).orElseThrow().getUrlImagen());
        assertEquals(3, stock(id));
    }

    @Test
    void altaConYSinStock() throws Exception {
        String bearer = "Bearer " + auth.crearToken();
        mvc.perform(multipart("/api/productos").param("nombre", "Con").param("precio", "10").param("stock", "7")
            .header("Authorization", bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.stock").value(7));
        mvc.perform(multipart("/api/productos").param("nombre", "Sin").param("precio", "10").param("stock", "")
            .header("Authorization", bearer)).andExpect(status().isOk()).andExpect(jsonPath("$.stock").isEmpty());
        mvc.perform(multipart("/api/productos").param("nombre", "Mal").param("precio", "10").param("stock", "-2")
            .header("Authorization", bearer)).andExpect(status().isBadRequest());
        assertEquals(2, productos.count());
        mvc.perform(get("/api/productos")).andExpect(jsonPath("$[0].stock").value(7));
    }
}
