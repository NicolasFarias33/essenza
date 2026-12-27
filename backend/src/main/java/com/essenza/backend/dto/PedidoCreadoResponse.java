package com.essenza.backend.dto;

import com.essenza.backend.model.Pedido;

import java.util.List;

/** Lo que se devuelve al crear un pedido: solo lo que necesita quien compró. */
public record PedidoCreadoResponse(Long id, Double total, String estado, String tipoEntrega,
                                    String codigoPago, String clienteEmail, String domicilioEnvio,
                                    List<DetallePedidoResponse> detalles) {

    public static PedidoCreadoResponse de(Pedido pedido) {
        return new PedidoCreadoResponse(pedido.getId(), pedido.getTotal(), pedido.getEstado(),
            pedido.getTipoEntrega(), pedido.getCodigoPago(), pedido.getClienteEmail(),
            pedido.getDomicilioEnvio(), DetallePedidoResponse.de(pedido.getDetalles()));
    }
}