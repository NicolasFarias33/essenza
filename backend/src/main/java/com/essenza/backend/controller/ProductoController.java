package com.essenza.backend.controller;

import com.essenza.backend.dto.ProductoRequest;
import com.essenza.backend.model.Producto;
import com.essenza.backend.repository.ProductoRepository;
import com.essenza.backend.security.Publico;
import com.essenza.backend.service.CloudinaryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;  // ← agregá este import
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@RestController
@RequestMapping("/api/productos")
@CrossOrigin(origins = "*")
public class ProductoController {

    private static final String STOCK_INVALIDO = "El stock no puede ser negativo.";

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private CloudinaryService cloudinaryService;

    @Publico
    @GetMapping
    public List<Producto> obtenerTodos() {
        return productoRepository.findAll();
    }

    @PostMapping
    public ResponseEntity<?> crearProducto(
        @ModelAttribute Producto producto,
        @RequestParam(value = "imagen", required = false) MultipartFile imagen) throws IOException {

        if (stockInvalido(producto.getStock())) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", STOCK_INVALIDO));
        }
        if (imagen != null && !imagen.isEmpty()) {
            String url = cloudinaryService.subirImagen(imagen);
            producto.setUrlImagen(url);
        }

        return ResponseEntity.ok(productoRepository.save(producto));
    }

    @DeleteMapping("/{id}")
    public void eliminarProducto(@PathVariable Long id) {
        productoRepository.deleteById(id);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(
        @PathVariable Long id,
        @RequestBody ProductoRequest datosNuevos
    ) {
        Integer stock = datosNuevos.getStock();
        Integer visto = datosNuevos.getStockAnterior();
        if (stockInvalido(stock)) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", STOCK_INVALIDO));
        }
        // Mientras se editaba pudo haber una venta: no se pisa el stock sin que el dueño vea el actual
        if (!Objects.equals(stock, visto)
            && productoRepository.corregirStock(id, visto == null ? -1 : visto, stock) == 0
            && productoRepository.existsById(id)) {
            Optional<Integer> actual = productoRepository.stockActual(id);
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("mensaje",
                "El stock cambió mientras editabas: ahora " + actual.map(n -> "es " + n).orElse("está sin control")
                    + ". Revisalo y guardá de nuevo."));
        }
        return productoRepository.findById(id)
            .map(producto -> {
                producto.setNombre(datosNuevos.getNombre());
                producto.setCategoria(datosNuevos.getCategoria());
                producto.setDescripcion(datosNuevos.getDescripcion());
                producto.setPrecio(datosNuevos.getPrecio());
                return ResponseEntity.ok(productoRepository.save(producto));
            })
            .orElse(ResponseEntity.notFound().build());
    }

    private static boolean stockInvalido(Integer stock) {
        return stock != null && stock < 0;
    }

    @PostMapping("/{id}/imagen")
    public ResponseEntity<Producto> subirImagen(
        @PathVariable Long id,
        @RequestParam MultipartFile imagen
    ) throws IOException {

        Producto producto = productoRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Producto no encontrado"));

        String url = cloudinaryService.subirImagen(imagen);
        producto.setUrlImagen(url);

        return ResponseEntity.ok(productoRepository.save(producto));
    }
}