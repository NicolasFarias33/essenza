package com.essenza.backend.repository;

import com.essenza.backend.model.Producto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Los cambios de stock devuelven 1 si se aplicaron, o 0 si no se cumple la condición. */
@Repository
public interface ProductoRepository extends JpaRepository<Producto, Long> {

    /** Devuelve 0 si no alcanza el stock o si el producto no lo controla. */
    @Transactional
    @Modifying
    @Query("update Producto p set p.stock = p.stock - :cantidad where p.id = :id and p.stock >= :cantidad")
    int descontarStock(Long id, int cantidad);

    @Transactional
    @Modifying
    @Query("update Producto p set p.stock = p.stock + :cantidad where p.id = :id and p.stock is not null")
    int reponerStock(Long id, int cantidad);

    /** Corrige el stock a mano, solo si sigue siendo el que se vio en el panel (-1 si no tenía control). */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update Producto p set p.stock = :nuevo where p.id = :id and coalesce(p.stock, -1) = :visto")
    int corregirStock(Long id, int visto, Integer nuevo);

    /** Vacío si el producto no controla stock. Lee la base, no el producto que ya estaba cargado. */
    @Query("select p.stock from Producto p where p.id = :id")
    Optional<Integer> stockActual(Long id);
}