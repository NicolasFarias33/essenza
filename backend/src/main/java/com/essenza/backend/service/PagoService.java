package com.essenza.backend.service;

import com.essenza.backend.model.DetallePedido;
import com.essenza.backend.model.Pedido;
import com.essenza.backend.repository.PedidoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cobra los pedidos con Mercado Pago. Un pedido se marca como pagado solo después de consultar
 * la orden en la API de Mercado Pago, nunca por lo que diga el navegador o el contenido de un aviso.
 */
@Service
public class PagoService {

    public static final String ACORDAR = "ACORDAR";
    public static final String MERCADO_PAGO = "MERCADO_PAGO";
    public static final String QR = "QR";

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APROBADO = "APROBADO";
    public static final String RECHAZADO = "RECHAZADO";
    public static final String VENCIDO = "VENCIDO";
    public static final String DEVUELTO = "DEVUELTO";

    /** Pausa mínima entre consultas a Mercado Pago por el mismo pedido. */
    private static final Duration PAUSA_CONSULTA = Duration.ofSeconds(3);
    /** Cuánto se guarda el stock si el cliente ya empezó a pagar, por ejemplo con un cupón de efectivo. */
    private static final Duration ESPERA_PAGO_EN_CURSO = Duration.ofDays(3);

    private static final Logger log = LoggerFactory.getLogger(PagoService.class);

    public record Medios(boolean mercadoPago, boolean qr) {
    }

    /** Con Mercado Pago viene la dirección a la que hay que ir a pagar; con QR, el texto del código. */
    public record PagoIniciado(String checkoutUrl, String qr) {
    }

    public record EstadoDelPago(Long pedidoId, Double total, String tipoEntrega, String domicilioEnvio,
                                String estadoPago) {
    }

    private final MercadoPagoClient mercadoPago;
    private final PedidoRepository pedidos;
    private final ApplicationEventPublisher eventos;
    private final TransactionTemplate transaccion;
    private final StockService stock;
    private final TaskScheduler agenda;
    private final Duration reserva;
    private final String urlTienda;
    private final Map<String, Instant> consultas = new ConcurrentHashMap<>();

    public PagoService(MercadoPagoClient mercadoPago, PedidoRepository pedidos, ApplicationEventPublisher eventos,
                       TransactionTemplate transaccion, StockService stock, TaskScheduler agenda,
                       @Value("${tienda.reserva}") Duration reserva, @Value("${tienda.url}") String urlTienda) {
        this.mercadoPago = mercadoPago;
        this.pedidos = pedidos;
        this.eventos = eventos;
        this.transaccion = transaccion;
        this.stock = stock;
        this.agenda = agenda;
        this.reserva = reserva;
        this.urlTienda = urlTienda.strip().replaceAll("/+$", "");
    }

    public Medios medios() {
        return new Medios(mercadoPago.disponible(), mercadoPago.qrDisponible());
    }

    boolean acepta(String medio) {
        return MERCADO_PAGO.equals(medio) && mercadoPago.disponible()
            || QR.equals(medio) && mercadoPago.qrDisponible();
    }

    /** Crea la orden de pago. Si el pedido tenía otra sin pagar, la anula para que no se pague dos veces. */
    public Optional<PagoIniciado> iniciar(String codigo, String medio) {
        return pedidos.findByCodigoPago(codigo).map(pedido -> {
            exigir(acepta(medio), "Ese medio de pago no está disponible.");
            exigirQueSePuedaPagar(pedido);
            int intento = pedido.getIntentosPago() + 1;
            exigir(pedidos.reservarIntento(pedido.getId(), intento, LocalDateTime.now(), nuevaReserva()) == 1,
                "Ya estamos generando tu pago.");
            try {
                if (pedido.getMpOrdenId() != null) {
                    anular(pedido.getId(), mercadoPago.buscar(pedido.getMpOrdenId()));
                }
                Pedido actual = transaccion.execute(t -> {
                    // Si la reserva había vencido, el stock ya se repuso: no se cobra sin volver a descontarlo
                    stock.retomarTodo(pedido.getId());
                    // Se vuelve a leer porque anular la orden anterior puede haber cambiado el pedido
                    Pedido leido = pedidos.findByCodigoPago(codigo).orElseThrow();
                    exigirQueSePuedaPagar(leido);
                    return leido;
                });
                OrdenMp orden = mercadoPago.crear(armarOrden(actual, medio, intento), codigo + "-" + intento);
                if (pedidos.guardarOrden(pedido.getId(), intento, orden.id(), medio) == 0) {
                    // Mientras tanto se pagó o se generó otro pago para el mismo pedido
                    mercadoPago.cancelar(orden.id());
                    throw new PedidoInvalidoException("El estado de tu pedido cambió. Actualizá la página.");
                }
                return QR.equals(medio)
                    ? new PagoIniciado(null, orden.respuestaQr().datos())
                    : new PagoIniciado(orden.checkoutUrl(), null);
            } catch (RestClientException e) {
                log.error("Pedido #{}: Mercado Pago no pudo generar el pago: {}", pedido.getId(), e.getMessage());
                throw new PagoNoDisponibleException(e);
            }
        });
    }

    /** Estado para la página del pedido. Consulta a Mercado Pago por si el aviso todavía no llegó. */
    public Optional<EstadoDelPago> consultar(String codigo) {
        return pedidos.findByCodigoPago(codigo).map(pedido -> {
            Pedido actual = pedido;
            if (PENDIENTE.equals(pedido.getEstadoPago()) && pedido.getMpOrdenId() != null && tocaConsultar(codigo)) {
                try {
                    registrar(mercadoPago.buscar(pedido.getMpOrdenId()));
                    actual = pedidos.findByCodigoPago(codigo).orElse(pedido);
                } catch (RestClientException e) {
                    log.warn("Pedido #{}: no se pudo consultar el pago: {}", pedido.getId(), e.getMessage());
                }
            }
            return new EstadoDelPago(actual.getId(), actual.getTotal(), actual.getTipoEntrega(),
                actual.getDomicilioEnvio(), actual.getEstadoPago());
        });
    }

    /**
     * Procesa un aviso de Mercado Pago. Devuelve false si la firma no es válida.
     * Si falla la consulta lanza un error, y Mercado Pago reintenta el aviso más tarde.
     */
    public boolean recibirAviso(String firma, String requestId, String tipo, String ordenId) {
        if (!mercadoPago.firmaValida(firma, requestId, ordenId)) {
            log.warn("Se rechazó un aviso de pago con firma inválida");
            return false;
        }
        if ("order".equals(tipo) && ordenId != null) {
            try {
                registrar(mercadoPago.buscar(ordenId));
            } catch (HttpClientErrorException.NotFound e) {
                log.warn("Aviso de una orden que no existe en Mercado Pago: {}", ordenId);
            }
        }
        return true;
    }

    private void exigirQueSePuedaPagar(Pedido pedido) {
        exigir(!APROBADO.equals(pedido.getEstadoPago()), "Este pedido ya está pago.");
        exigir(!DEVUELTO.equals(pedido.getEstadoPago()) && !"CANCELADO".equals(pedido.getEstado()),
            "Este pedido está cancelado. Hacé uno nuevo desde el catálogo.");
    }

    /** Deja la orden sin efecto. Falla si ya se pagó o si Mercado Pago está procesando el pago. */
    private void anular(Long pedidoId, OrdenMp orden) {
        registrar(orden);
        String estado = estadoDe(orden);
        exigir(!APROBADO.equals(estado), "Este pedido ya está pago.");
        if (PENDIENTE.equals(estado)) {
            try {
                mercadoPago.cancelar(orden.id());
            } catch (HttpClientErrorException e) {
                log.warn("Pedido #{}: no se pudo anular la orden {}: {}", pedidoId, orden.id(), e.getMessage());
                throw new PedidoInvalidoException(
                    "Mercado Pago todavía está procesando un pago de este pedido. Esperá unos minutos.");
            }
        }
    }

    /** Se llama antes de cancelar un pedido, para que no se pague después. Falla si se acaba de pagar. */
    void cerrar(Pedido pedido) {
        if (pedido.getMpOrdenId() == null || APROBADO.equals(pedido.getEstadoPago())
            || DEVUELTO.equals(pedido.getEstadoPago())) {
            return;
        }
        try {
            anular(pedido.getId(), mercadoPago.buscar(pedido.getMpOrdenId()));
        } catch (RestClientException e) {
            // El dueño tiene que poder cancelar aunque Mercado Pago no responda
            log.warn("Pedido #{}: se cancela sin anular su orden de pago: {}", pedido.getId(), e.getMessage());
        }
    }

    /**
     * Hasta cuándo se le guarda el stock a un pedido sin pagar. Deja agendada la revisión para ese momento,
     * en vez de consultar la base cada tanto, para que Neon pueda suspenderla cuando no hay ventas.
     */
    LocalDateTime nuevaReserva() {
        agenda.schedule(this::vencerReservas, Instant.now().plus(reserva).plusSeconds(1));
        return LocalDateTime.now().plus(reserva);
    }

    /** Al reiniciar se pierden las revisiones agendadas. */
    @EventListener(ApplicationReadyEvent.class)
    public void retomarRevisiones() {
        agenda.schedule(this::vencerReservas, Instant.now());
        nuevaReserva();
    }

    /** Repone el stock de los pedidos online que no se pagaron a tiempo. El cliente puede volver a intentar. */
    public void vencerReservas() {
        for (Pedido pedido : pedidos.reservasVencidas(LocalDateTime.now())) {
            Long id = pedido.getId();
            int intento = pedido.getIntentosPago();
            try {
                if (cerrarPagoAbandonado(pedido)) {
                    transaccion.executeWithoutResult(t -> {
                        if (pedidos.vencerPago(id, intento) == 1) {
                            stock.reponer(id);
                            log.info("Pedido #{}: venció sin pagarse y se repuso el stock", id);
                        }
                    });
                    continue;
                }
            } catch (RuntimeException e) {
                log.warn("Pedido #{}: se mantiene la reserva de stock: {}", id, e.getMessage());
            }
            pedidos.extenderReserva(id, intento, nuevaReserva());
        }
    }

    /** Devuelve false si el cliente todavía puede completar el pago, por ejemplo con un cupón de efectivo. */
    private boolean cerrarPagoAbandonado(Pedido pedido) {
        if (pedido.getMpOrdenId() == null) {
            return true;
        }
        OrdenMp orden;
        try {
            orden = mercadoPago.buscar(pedido.getMpOrdenId());
        } catch (HttpClientErrorException.NotFound e) {
            return true;
        }
        boolean enCurso = PENDIENTE.equals(estadoDe(orden)) && !"created".equals(orden.status());
        if (enCurso && pedido.getFechaIntento().plus(ESPERA_PAGO_EN_CURSO).isAfter(LocalDateTime.now())) {
            return false;
        }
        anular(pedido.getId(), orden);
        return true;
    }

    private void registrar(OrdenMp orden) {
        transaccion.executeWithoutResult(t -> {
            Pedido pedido = codigoDe(orden).flatMap(pedidos::findByCodigoPago).orElse(null);
            if (pedido == null) {
                log.warn("La orden {} no corresponde a ningún pedido de la tienda", orden.id());
                return;
            }
            String anterior = pedido.getEstadoPago();
            String nuevo = estadoDe(orden);
            boolean esLaActual = orden.id().equals(pedido.getMpOrdenId());

            if (APROBADO.equals(nuevo) && APROBADO.equals(anterior) && !esLaActual) {
                log.error("Pedido #{}: PAGO DUPLICADO en la orden {}. Hay que devolverlo desde Mercado Pago",
                    pedido.getId(), orden.id());
            }
            boolean corresponde = switch (anterior) {
                case APROBADO -> esLaActual && DEVUELTO.equals(nuevo);
                case DEVUELTO -> false;
                default -> !nuevo.equals(anterior) && (esLaActual || APROBADO.equals(nuevo));
            };
            if (!corresponde) {
                return;
            }
            if (APROBADO.equals(nuevo) && total(pedido).compareTo(orden.total()) != 0) {
                log.error("Pedido #{}: la orden {} es por {} y el pedido por {}. No se marca como pagado",
                    pedido.getId(), orden.id(), orden.total(), total(pedido));
                return;
            }
            LocalDateTime fechaPago = APROBADO.equals(nuevo) ? LocalDateTime.now() : pedido.getFechaPago();
            // Solo cambia si nadie lo cambió antes: así el mail sale una sola vez aunque lleguen dos avisos juntos
            if (pedidos.cambiarEstadoPago(pedido.getId(), anterior, nuevo, orden.id(), fechaPago) == 1) {
                log.info("Pedido #{}: pago {}", pedido.getId(), nuevo);
                if (APROBADO.equals(nuevo)) {
                    confirmarVenta(pedido.getId());
                } else if (DEVUELTO.equals(nuevo)) {
                    reponerDevolucion(pedido.getId());
                }
            }
        });
    }

    private void confirmarVenta(Long pedidoId) {
        // Si la reserva había vencido, el stock se repuso y lo pudo haber comprado otra persona
        boolean completo = stock.retomarLoQueHaya(pedidoId);
        Pedido pedido = pedidos.findById(pedidoId).orElseThrow();
        if (!completo || "CANCELADO".equals(pedido.getEstado())) {
            pedido.setFaltaStock(true);
            log.error("Pedido #{}: SE PAGÓ SIN STOCK RESERVADO. Si no se puede entregar, hay que devolver el pago",
                pedidoId);
        }
        eventos.publishEvent(PedidoCreado.de(pedido));
    }

    /** Si ya se había entregado, las unidades no vuelven solas: el dueño las suma cuando las recibe. */
    private void reponerDevolucion(Long pedidoId) {
        if (!"ENTREGADO".equals(pedidos.findById(pedidoId).orElseThrow().getEstado())) {
            stock.reponer(pedidoId);
        }
    }

    static String estadoDe(OrdenMp orden) {
        return switch (orden.status()) {
            case "processed" -> APROBADO;
            case "failed" -> RECHAZADO;
            case "canceled", "expired" -> VENCIDO;
            case "refunded", "charged_back" -> DEVUELTO;
            default -> PENDIENTE;
        };
    }

    private Map<String, Object> armarOrden(Pedido pedido, String medio, int intento) {
        String total = total(pedido).toPlainString();
        Map<String, Object> orden = new HashMap<>();
        orden.put("total_amount", total);
        orden.put("external_reference", pedido.getId() + "-" + pedido.getCodigoPago() + "-" + intento);
        orden.put("description", "Pedido #" + pedido.getId() + " - Essenza");
        if (QR.equals(medio)) {
            orden.put("type", "qr");
            orden.put("expiration_time", "PT15M");
            orden.put("config", Map.of("qr", Map.of("external_pos_id", mercadoPago.cajaQr(), "mode", "dynamic")));
            orden.put("transactions", Map.of("payments", List.of(Map.of("amount", total))));
            orden.put("items", pedido.getDetalles().stream().map(d -> {
                Map<String, Object> item = item(d);
                item.put("unit_measure", "unidad");
                return item;
            }).toList());
        } else {
            orden.put("type", "online");
            orden.put("processing_mode", "manual");
            orden.put("payer", Map.of("email", pedido.getClienteEmail()));
            orden.put("config", configCheckout(pedido));
            orden.put("items", pedido.getDetalles().stream().map(PagoService::item).toList());
        }
        return orden;
    }

    private Map<String, Object> configCheckout(Pedido pedido) {
        Map<String, Object> config = new HashMap<>();
        config.put("statement_descriptor", "ESSENZA");
        // Mercado Pago no admite volver a localhost: en local el cliente no regresa solo a la tienda
        if (urlTienda.startsWith("https://")) {
            String vuelta = urlTienda + "/pago/" + pedido.getCodigoPago();
            config.put("online", Map.of("success_url", vuelta, "failure_url", vuelta, "pending_url", vuelta,
                "auto_return", "approved"));
        }
        return config;
    }

    private static Map<String, Object> item(DetallePedido detalle) {
        String nombre = detalle.getProducto().getNombre();
        Map<String, Object> item = new HashMap<>();
        item.put("title", nombre.length() > 150 ? nombre.substring(0, 150) : nombre);
        item.put("quantity", detalle.getCantidad());
        item.put("unit_price", pesos(detalle.getPrecioUnitario()).toPlainString());
        return item;
    }

    private static BigDecimal total(Pedido pedido) {
        return pedido.getDetalles().stream()
            .map(d -> pesos(d.getPrecioUnitario()).multiply(BigDecimal.valueOf(d.getCantidad())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal pesos(Double monto) {
        return BigDecimal.valueOf(monto).setScale(2, RoundingMode.HALF_UP);
    }

    /** La referencia es "pedido-código-intento". */
    private static Optional<String> codigoDe(OrdenMp orden) {
        String[] partes = orden.referencia() == null ? new String[0] : orden.referencia().split("-");
        return partes.length == 3 ? Optional.of(partes[1]) : Optional.empty();
    }

    private boolean tocaConsultar(String codigo) {
        Instant ahora = Instant.now();
        consultas.values().removeIf(ultima -> ultima.isBefore(ahora.minus(PAUSA_CONSULTA)));
        return consultas.putIfAbsent(codigo, ahora) == null;
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw new PedidoInvalidoException(mensaje);
        }
    }
}
