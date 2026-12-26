package com.essenza.backend.repository;

import com.essenza.backend.model.Pedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Los cambios devuelven 1 si se aplicaron, o 0 si otro pedido simultáneo se adelantó. */
@Repository
public interface PedidoRepository extends JpaRepository<Pedido, Long> {

    Optional<Pedido> findByCodigoPago(String codigoPago);

    @Transactional
    @Modifying
    @Query("""
        update Pedido p set p.intentosPago = :intento, p.fechaIntento = :ahora, p.reservaHasta = :reservaHasta
        where p.id = :id and p.intentosPago = :intento - 1""")
    int reservarIntento(Long id, int intento, LocalDateTime ahora, LocalDateTime reservaHasta);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
        update Pedido p set p.mpOrdenId = :ordenId, p.medioPago = :medio, p.estadoPago = 'PENDIENTE'
        where p.id = :id and p.intentosPago = :intento and p.estadoPago not in ('APROBADO', 'DEVUELTO')
          and p.estado <> 'CANCELADO'""")
    int guardarOrden(Long id, int intento, String ordenId, String medio);

    /** Salvo que se haya pagado, lo que le pase a una orden que ya se reemplazó no cambia el pedido. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
        update Pedido p set p.estadoPago = :nuevo, p.mpOrdenId = :ordenId, p.fechaPago = :fechaPago
        where p.id = :id and p.estadoPago = :anterior and (p.mpOrdenId = :ordenId or :nuevo = 'APROBADO')""")
    int cambiarEstadoPago(Long id, String anterior, String nuevo, String ordenId, LocalDateTime fechaPago);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update Pedido p set p.estado = :nuevo where p.id = :id and p.estado = 'PENDIENTE'")
    int cambiarEstado(Long id, String nuevo);

    /**
     * Va antes de mover el stock de un pedido ya guardado: así no se repone ni se descuenta dos veces.
     * Un pedido cancelado no vuelve a descontar.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
        update Pedido p set p.stockDescontado = :nuevo
        where p.id = :id and p.stockDescontado <> :nuevo and (:nuevo = false or p.estado <> 'CANCELADO')""")
    int marcarStock(Long id, boolean nuevo);

    @Query("""
        select p from Pedido p
        where p.stockDescontado = true and p.estado = 'PENDIENTE' and p.reservaHasta <= :ahora
          and p.estadoPago in ('PENDIENTE', 'RECHAZADO', 'VENCIDO')""")
    List<Pedido> reservasVencidas(LocalDateTime ahora);

    /** No vence si mientras tanto se pagó o el cliente empezó otro intento. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
        update Pedido p set p.estadoPago = 'VENCIDO'
        where p.id = :id and p.intentosPago = :intento and p.estadoPago in ('PENDIENTE', 'RECHAZADO', 'VENCIDO')""")
    int vencerPago(Long id, int intento);

    @Transactional
    @Modifying
    @Query("update Pedido p set p.reservaHasta = :hasta where p.id = :id and p.intentosPago = :intento")
    int extenderReserva(Long id, int intento, LocalDateTime hasta);
}
