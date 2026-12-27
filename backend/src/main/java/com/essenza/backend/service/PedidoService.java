package com.essenza.backend.service;

import com.essenza.backend.dto.ClienteRequest;
import com.essenza.backend.dto.DetallePedidoRequest;
import com.essenza.backend.dto.PedidoRequest;
import com.essenza.backend.model.Cliente;
import com.essenza.backend.model.DetallePedido;
import com.essenza.backend.model.Pedido;
import com.essenza.backend.model.Producto;
import com.essenza.backend.repository.ClienteRepository;
import com.essenza.backend.repository.PedidoRepository;
import com.essenza.backend.repository.ProductoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class PedidoService {

    private static final Logger log = LoggerFactory.getLogger(PedidoService.class);

    static final String RETIRO = "RETIRO_LOCAL";
    static final String ENVIO = "ENVIO_DOMICILIO";
    private static final int MAX_CANTIDAD = 100;
    private static final int MAX_ITEMS = 100;
    private static final Pattern EMAIL = Pattern.compile("[^\\s@<>,;\"]+@[^\\s@<>,;\"]+\\.[^\\s@<>,;\"]{2,}");
    private static final Pattern TELEFONO = Pattern.compile("[0-9+()\\-\\s]{8,30}");

    private final PedidoRepository pedidoRepository;
    private final ProductoRepository productoRepository;
    private final ClienteRepository clienteRepository;
    private final ApplicationEventPublisher eventos;
    private final PagoService pagos;
    private final StockService stock;
    private final TransactionTemplate transaccion;

    public PedidoService(PedidoRepository pedidoRepository, ProductoRepository productoRepository,
                         ClienteRepository clienteRepository, ApplicationEventPublisher eventos,
                         PagoService pagos, StockService stock, TransactionTemplate transaccion) {
        this.pedidoRepository = pedidoRepository;
        this.productoRepository = productoRepository;
        this.clienteRepository = clienteRepository;
        this.eventos = eventos;
        this.pagos = pagos;
        this.stock = stock;
        this.transaccion = transaccion;
    }

    @Transactional
    public Pedido crearPedido(PedidoRequest request) {
        List<DetallePedidoRequest> carrito = request.getCarrito();
        exigir(carrito != null && !carrito.isEmpty(), "El carrito está vacío.");
        exigir(carrito.size() <= MAX_ITEMS, "El carrito tiene demasiados productos.");
        exigir(RETIRO.equals(request.getTipoEntrega()) || ENVIO.equals(request.getTipoEntrega()),
            "Elegí un método de entrega.");
        String medioPago = request.getMedioPago() == null ? PagoService.ACORDAR : request.getMedioPago();
        boolean pagoOnline = !PagoService.ACORDAR.equals(medioPago);
        exigir(!pagoOnline || pagos.acepta(medioPago), "Ese medio de pago no está disponible.");

        Pedido pedido = new Pedido();
        pedido.setMedioPago(medioPago);
        pedido.setTipoEntrega(request.getTipoEntrega());
        cargarDatosDeContacto(pedido, request.getCliente());

        double total = 0.0;
        for (DetallePedidoRequest item : carrito) {
            exigir(item.getProductoId() != null && item.getCantidad() != null
                && item.getCantidad() >= 1 && item.getCantidad() <= MAX_CANTIDAD,
                "Revisá las cantidades del carrito.");
            Producto prod = productoRepository.findById(item.getProductoId())
                .orElseThrow(() -> new PedidoInvalidoException(
                    "Uno de los productos ya no está disponible. Quitalo del carrito y probá de nuevo."));

            DetallePedido detalle = new DetallePedido();
            detalle.setProducto(prod);
            detalle.setCantidad(item.getCantidad());
            detalle.setPrecioUnitario(prod.getPrecio());

            pedido.addDetalle(detalle);
            total += (prod.getPrecio() * item.getCantidad());
        }
        pedido.setTotal(total);
        if (pagoOnline) {
            exigir(total > 0, "Este pedido no se puede pagar online. Elegí acordar el pago.");
            pedido.setEstadoPago(PagoService.PENDIENTE);
            pedido.setCodigoPago(UUID.randomUUID().toString().replace("-", ""));
            pedido.setIntentosPago(0);
            pedido.setReservaHasta(pagos.nuevaReserva());
        }
        pedido.setCliente(registrarCliente(pedido));
        stock.descontarTodo(pedido.getDetalles());
        pedido.setStockDescontado(true);

        Pedido guardado = pedidoRepository.save(pedido);
        log.info("Pedido {} creado: total {}, medio de pago {}",
            guardado.getId(), guardado.getTotal(), guardado.getMedioPago());
        if (!pagoOnline) {
            eventos.publishEvent(PedidoCreado.de(guardado));
        }
        return guardado;
    }

    private void cargarDatosDeContacto(Pedido pedido, ClienteRequest datos) {
        exigir(datos != null, "Completá tus datos de contacto.");
        String nombre = limpiar(datos.getNombre());
        String email = limpiar(datos.getEmail()).toLowerCase(Locale.ROOT);
        String telefono = limpiar(datos.getTelefono());
        exigir(nombre.length() >= 2 && nombre.length() <= 100, "Ingresá tu nombre y apellido.");
        exigir(email.length() <= 254 && EMAIL.matcher(email).matches(), "Ingresá un mail válido.");
        exigir(TELEFONO.matcher(telefono).matches() && telefono.chars().filter(Character::isDigit).count() >= 8,
            "Ingresá un número de celular válido.");

        pedido.setClienteNombre(nombre);
        pedido.setClienteEmail(email);
        pedido.setClienteTelefono(telefono);
        if (ENVIO.equals(pedido.getTipoEntrega())) {
            String domicilio = limpiar(datos.getDomicilio());
            exigir(domicilio.length() >= 5 && domicilio.length() <= 250, "Ingresá el domicilio de envío.");
            pedido.setDomicilioEnvio(domicilio);
        }
    }

    private Cliente registrarCliente(Pedido pedido) {
        // Si el cliente ya existe, se deja como está: cada compra no pisa sus datos anteriores.
        return clienteRepository.findByEmail(pedido.getClienteEmail()).orElseGet(() -> {
            Cliente nuevo = new Cliente();
            nuevo.setEmail(pedido.getClienteEmail());
            nuevo.setNombre(pedido.getClienteNombre());
            nuevo.setTelefono(pedido.getClienteTelefono());
            if (pedido.getDomicilioEnvio() != null) {
                nuevo.setDomicilio(pedido.getDomicilioEnvio());
            }
            return clienteRepository.save(nuevo);
        });
    }

    private static String limpiar(String valor) {
        return valor == null ? "" : valor.strip().replaceAll("\\s+", " ");
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new PedidoInvalidoException(mensaje);
        }
    }

    public List<Pedido> listarPedidos() {
        return pedidoRepository.findAll();
    }

    /** Entrega o cancela un pedido pendiente. Al cancelarlo, el stock vuelve a la venta. */
    public Pedido cambiarEstado(Long pedidoId, String nuevoEstado) {
        boolean cancela = "CANCELADO".equals(nuevoEstado);
        exigir(cancela || "ENTREGADO".equals(nuevoEstado), "Ese estado no existe.");
        Pedido pedido = pedidoRepository.findById(pedidoId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ese pedido no existe."));
        String yaResuelto = "Este pedido ya se entregó o se canceló.";
        exigir("PENDIENTE".equals(pedido.getEstado()), yaResuelto);
        if (cancela) {
            pagos.cerrar(pedido);
        }
        Pedido actualizado = transaccion.execute(t -> {
            exigir(pedidoRepository.cambiarEstado(pedidoId, nuevoEstado) == 1, yaResuelto);
            if (cancela) {
                stock.reponer(pedidoId);
            } else {
                // Un pedido online vencido pudo haberse pagado de otra forma: lo que se entrega sale del stock
                stock.retomarLoQueHaya(pedidoId);
            }
            return pedidoRepository.findById(pedidoId).orElseThrow();
        });
        log.info("Pedido {}: nuevo estado {}", pedidoId, nuevoEstado);
        return actualizado;
    }
}
