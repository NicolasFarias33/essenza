package com.essenza.backend.controller;

import com.essenza.backend.dto.PedidoAdminResponse;
import com.essenza.backend.dto.PedidoCreadoResponse;
import com.essenza.backend.dto.PedidoRequest;
import com.essenza.backend.model.Pedido;
import com.essenza.backend.security.IpCliente;
import com.essenza.backend.security.LimitadorPeticiones;
import com.essenza.backend.security.Publico;
import com.essenza.backend.service.PedidoService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pedidos")
public class PedidoController {

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private LimitadorPeticiones limite;

    @Autowired
    private IpCliente ipCliente;

    /** Configurable para que las pruebas no choquen con el límite de producción. */
    @Value("${rate-limit.pedidos-por-hora:30}")
    private int maxPedidosPorHora;

    @Publico
    @PostMapping
    public ResponseEntity<PedidoCreadoResponse> crear(@RequestBody PedidoRequest request,
                                                      HttpServletRequest servlet) {
        String clave = "pedidos:" + ipCliente.de(servlet);
        if (limite.demasiado(clave, maxPedidosPorHora, Duration.ofHours(1))) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Se hicieron muchos pedidos seguidos desde tu conexión. Probá de nuevo en un rato o escribinos.");
        }
        limite.registrar(clave);
        Pedido nuevoPedido = pedidoService.crearPedido(request);
        return ResponseEntity.ok(PedidoCreadoResponse.de(nuevoPedido));
    }

    @GetMapping
    public ResponseEntity<List<PedidoAdminResponse>> listar() {
        return ResponseEntity.ok(pedidoService.listarPedidos().stream().map(PedidoAdminResponse::de).toList());
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<PedidoAdminResponse> cambiarEstado(
        @PathVariable Long id,
        @RequestBody Map<String, String> body
    ) {
        String nuevoEstado = body.get("estado");
        Pedido pedido = pedidoService.cambiarEstado(id, nuevoEstado);
        return ResponseEntity.ok(PedidoAdminResponse.de(pedido));
    }
}