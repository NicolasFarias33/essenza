package com.essenza.backend.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data; 
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data 
@Entity
@Table(name = "pedidos")
public class Pedido {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime fechaCreacion;

    private String estado;

    private String tipoEntrega;

    private Double total;

    // Datos de contacto tal como se cargaron en esta compra.
    // Los pedidos anteriores a este cambio los tienen vacíos.
    private String clienteNombre;
    private String clienteEmail;
    private String clienteTelefono;
    private String domicilioEnvio;

    // ACORDAR, MERCADO_PAGO o QR. Lo que sigue queda vacío si el pago se acuerda con el cliente.
    private String medioPago;
    private String estadoPago;
    /** Va en la dirección de la página de pago. Es al azar para que nadie vea pedidos ajenos. */
    @Column(unique = true)
    private String codigoPago;
    private String mpOrdenId;
    private Integer intentosPago;
    private LocalDateTime fechaIntento;
    private LocalDateTime fechaPago;

    /** Falso si el stock ya se repuso. Vacío en los pedidos anteriores al control de stock. */
    private Boolean stockDescontado;
    /** Hasta cuándo se le guarda el stock a un pedido online sin pagar. */
    private LocalDateTime reservaHasta;
    /** El pago entró cuando el pedido ya no tenía el stock reservado, y no se pudo volver a descontar todo. */
    private Boolean faltaStock;

    @ManyToOne
    @JoinColumn(name = "cliente_id")
    @JsonIgnore
    private Cliente cliente;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetallePedido> detalles = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        fechaCreacion = LocalDateTime.now();
        if (estado == null) estado = "PENDIENTE";
    }

    public void addDetalle(DetallePedido detalle) {
        detalles.add(detalle);
        detalle.setPedido(this);
    }

    public Pedido() {}
}