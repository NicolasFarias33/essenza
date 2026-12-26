package com.essenza.backend.service;

import com.essenza.backend.model.Pedido;

import java.util.List;

/**
 * Copia de los datos del pedido que necesitan los avisos por mail.
 * Con pago online se publica cuando el pago se acredita; si no, al recibir el pedido.
 */
public record PedidoCreado(Long id, String nombre, String email, String telefono, String domicilio,
                           boolean envio, boolean pagado, boolean faltaStock, double total, List<Item> items) {

    public record Item(String producto, int cantidad, double precioUnitario) {
    }

    static PedidoCreado de(Pedido p) {
        return new PedidoCreado(p.getId(), p.getClienteNombre(), p.getClienteEmail(), p.getClienteTelefono(),
            p.getDomicilioEnvio(), PedidoService.ENVIO.equals(p.getTipoEntrega()),
            PagoService.APROBADO.equals(p.getEstadoPago()), Boolean.TRUE.equals(p.getFaltaStock()), p.getTotal(),
            p.getDetalles().stream()
                .map(d -> new Item(d.getProducto().getNombre(), d.getCantidad(), d.getPrecioUnitario()))
                .toList());
    }
}
