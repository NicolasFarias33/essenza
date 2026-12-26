package com.essenza.backend.service;

import com.essenza.backend.model.DetallePedido;
import com.essenza.backend.repository.PedidoRepository;
import com.essenza.backend.repository.ProductoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Descuenta y repone el stock de los pedidos. Los productos sin stock cargado se venden sin límite.
 * Va siempre dentro de la transacción de quien lo llama: el stock cambia junto con el pedido, o no cambia.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class StockService {

    /** Siempre en el mismo orden, para que dos compras simultáneas no se bloqueen entre sí. */
    private static final Comparator<DetallePedido> POR_PRODUCTO = Comparator.comparing(d -> d.getProducto().getId());

    private final ProductoRepository productos;
    private final PedidoRepository pedidos;

    public StockService(ProductoRepository productos, PedidoRepository pedidos) {
        this.productos = productos;
        this.pedidos = pedidos;
    }

    /** Descuenta un pedido nuevo. Si no alcanza el stock de algún producto, falla y no descuenta nada. */
    public void descontarTodo(List<DetallePedido> detalles) {
        List<DetallePedido> faltantes = descontar(detalles);
        if (!faltantes.isEmpty()) {
            throw new PedidoInvalidoException(faltantes.stream().map(this::explicar).distinct()
                .collect(Collectors.joining(" ")));
        }
    }

    /** Vuelve a descontar un pedido al que ya se le repuso el stock. Falla si no alcanza. */
    public void retomarTodo(Long pedidoId) {
        if (pedidos.marcarStock(pedidoId, true) == 1) {
            descontarTodo(pedidos.findById(pedidoId).orElseThrow().getDetalles());
        }
    }

    /** Como {@link #retomarTodo}, para ventas que ya no se pueden frenar. Devuelve false si faltó algo. */
    public boolean retomarLoQueHaya(Long pedidoId) {
        return pedidos.marcarStock(pedidoId, true) == 0
            || descontar(pedidos.findById(pedidoId).orElseThrow().getDetalles()).isEmpty();
    }

    /** Devuelve a la venta lo que descontó el pedido. Repetirlo no repone de nuevo. */
    public void reponer(Long pedidoId) {
        if (pedidos.marcarStock(pedidoId, false) == 0) {
            return;
        }
        pedidos.findById(pedidoId).orElseThrow().getDetalles().stream()
            .filter(d -> Boolean.TRUE.equals(d.getStockDescontado()))
            .sorted(POR_PRODUCTO)
            .forEach(d -> {
                productos.reponerStock(d.getProducto().getId(), d.getCantidad());
                d.setStockDescontado(false);
            });
    }

    /** Devuelve los renglones que no se pudieron descontar. */
    private List<DetallePedido> descontar(List<DetallePedido> detalles) {
        List<DetallePedido> faltantes = new ArrayList<>();
        for (DetallePedido detalle : detalles.stream().sorted(POR_PRODUCTO).toList()) {
            Long productoId = detalle.getProducto().getId();
            boolean descontado = productos.descontarStock(productoId, detalle.getCantidad()) == 1;
            detalle.setStockDescontado(descontado);
            if (!descontado && productos.stockActual(productoId).isPresent()) {
                faltantes.add(detalle);
            }
        }
        return faltantes;
    }

    private String explicar(DetallePedido detalle) {
        String nombre = detalle.getProducto().getNombre();
        int quedan = productos.stockActual(detalle.getProducto().getId()).orElse(0);
        return switch (quedan) {
            case 0 -> "No queda stock de " + nombre + ".";
            case 1 -> "Solo queda 1 unidad de " + nombre + ".";
            default -> "Solo quedan " + quedan + " unidades de " + nombre + ".";
        };
    }
}
