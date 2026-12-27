package com.essenza.backend.dto;

import com.essenza.backend.model.DetallePedido;

import java.util.List;

/** Un renglón del pedido, sin la entidad Producto completa. */
public record DetallePedidoResponse(String productoNombre, Integer cantidad, Double precioUnitario) {

    public static List<DetallePedidoResponse> de(List<DetallePedido> detalles) {
        return detalles.stream()
            .map(d -> new DetallePedidoResponse(
                d.getProducto() == null ? null : d.getProducto().getNombre(),
                d.getCantidad(), d.getPrecioUnitario()))
            .toList();
    }
}