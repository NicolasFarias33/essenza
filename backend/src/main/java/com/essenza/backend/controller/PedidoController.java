package com.essenza.backend.controller;

import com.essenza.backend.dto.PedidoRequest;
import com.essenza.backend.model.Pedido;
import com.essenza.backend.security.Publico;
import com.essenza.backend.service.PedidoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pedidos")
@CrossOrigin(origins = "*") 
public class PedidoController {

    @Autowired
    private PedidoService pedidoService;

    @Publico
    @PostMapping
    public ResponseEntity<Pedido> crear(@RequestBody PedidoRequest request) {
        Pedido nuevoPedido = pedidoService.crearPedido(request);
        return ResponseEntity.ok(nuevoPedido);
    }
    @GetMapping
    public ResponseEntity<List<Pedido>> listar() {
        return ResponseEntity.ok(pedidoService.listarPedidos());
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<Pedido> cambiarEstado(
        @PathVariable Long id,
        @RequestBody Map<String, String> body
    ) {
        String nuevoEstado = body.get("estado");
        Pedido pedido = pedidoService.cambiarEstado(id, nuevoEstado);
        return ResponseEntity.ok(pedido);
    }
}
