package com.essenza.backend.dto;

import lombok.Data;
import java.util.List;

@Data
public class PedidoRequest {
    private String tipoEntrega;
    /** ACORDAR, MERCADO_PAGO o QR. Si no viene, se acuerda con el cliente. */
    private String medioPago;
    private ClienteRequest cliente;
    private List<DetallePedidoRequest> carrito;
}