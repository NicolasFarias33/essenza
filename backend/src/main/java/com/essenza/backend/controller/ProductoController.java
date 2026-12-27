package com.essenza.backend.controller;

import com.essenza.backend.dto.ProductoRequest;
import com.essenza.backend.model.Producto;
import com.essenza.backend.repository.ProductoRepository;
import com.essenza.backend.security.Publico;
import com.essenza.backend.service.CloudinaryService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@RestController
@RequestMapping("/api/productos")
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
        @ModelAttribute @Valid ProductoRequest datos,
        @RequestParam(value = "imagen", required = false) MultipartFile imagen) {

        if (stockInvalido(datos.getStock())) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", STOCK_INVALIDO));
        }
        // Se arma el producto campo por campo: el cliente nunca manda id ni urlImagen.
        Producto producto = new Producto();
        producto.setNombre(datos.getNombre());
        producto.setCategoria(datos.getCategoria());
        producto.setDescripcion(datos.getDescripcion());
        producto.setPrecio(datos.getPrecio());
        producto.setStock(datos.getStock());
        if (imagen != null && !imagen.isEmpty()) {
            producto.setUrlImagen(cloudinaryService.subirImagen(imagen));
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
        @RequestBody @Valid ProductoRequest datosNuevos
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
    ) {

        Producto producto = productoRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ese producto ya no existe."));

        String url = cloudinaryService.subirImagen(imagen);
        producto.setUrlImagen(url);

        return ResponseEntity.ok(productoRepository.save(producto));
    }
}