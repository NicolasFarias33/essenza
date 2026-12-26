package com.essenza.backend.controller;

import com.essenza.backend.security.Publico;
import com.essenza.backend.service.PagoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** El código de pago identifica al pedido: es al azar y solo lo conoce quien hizo la compra. */
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class PagoController {

    private final PagoService pagos;

    public PagoController(PagoService pagos) {
        this.pagos = pagos;
    }

    @Publico
    @GetMapping("/pagos/medios")
    public PagoService.Medios medios() {
        return pagos.medios();
    }

    @Publico
    @PostMapping("/pagos/{codigo}")
    public ResponseEntity<PagoService.PagoIniciado> iniciar(@PathVariable String codigo,
                                                           @RequestBody Map<String, String> body) {
        return ResponseEntity.of(pagos.iniciar(codigo, body.get("medio")));
    }

    @Publico
    @GetMapping("/pagos/{codigo}")
    public ResponseEntity<PagoService.EstadoDelPago> consultar(@PathVariable String codigo) {
        return ResponseEntity.of(pagos.consultar(codigo));
    }

    @Publico
    @PostMapping("/webhooks/mercadopago")
    public ResponseEntity<Void> aviso(@RequestHeader(name = "x-signature", required = false) String firma,
                                      @RequestHeader(name = "x-request-id", required = false) String requestId,
                                      @RequestParam(name = "type", required = false) String tipo,
                                      @RequestParam(name = "data.id", required = false) String ordenId) {
        return pagos.recibirAviso(firma, requestId, tipo, ordenId)
            ? ResponseEntity.ok().build()
            : ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
}
