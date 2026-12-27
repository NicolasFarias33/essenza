package com.essenza.backend.dto;

import com.essenza.backend.model.Pedido;

import java.time.LocalDateTime;
import java.util.List;

/** Lo que ve el panel de administración en la lista de pedidos: los datos del cliente y del pago, sin internals. */
public record PedidoAdminResponse(Long id, LocalDateTime fechaCreacion, String estado, String tipoEntrega,
                                  Double total, String clienteNombre, String clienteEmail, String clienteTelefono,
                                  String domicilioEnvio, String medioPago, String estadoPago, LocalDateTime fechaPago,
                                  Boolean faltaStock, List<DetallePedidoResponse> detalles) {

    public static PedidoAdminResponse de(Pedido pedido) {
        return new PedidoAdminResponse(pedido.getId(), pedido.getFechaCreacion(), pedido.getEstado(),
            pedido.getTipoEntrega(), pedido.getTotal(), pedido.getClienteNombre(), pedido.getClienteEmail(),
            pedido.getClienteTelefono(), pedido.getDomicilioEnvio(), pedido.getMedioPago(),
            pedido.getEstadoPago(), pedido.getFechaPago(), pedido.getFaltaStock(),
            DetallePedidoResponse.de(pedido.getDetalles()));
    }
}