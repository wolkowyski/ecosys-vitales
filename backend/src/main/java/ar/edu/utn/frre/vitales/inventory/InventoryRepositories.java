package ar.edu.utn.frre.vitales.inventory;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Kind;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Movement;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Supplier;

public final class InventoryRepositories {

    private InventoryRepositories() {
    }

    public interface Items extends JpaRepository<Item, Long> {
        List<Item> findByKindOrderByNameAsc(Kind kind);

        List<Item> findAllByOrderByKindAscNameAsc();

        boolean existsByKindAndNameIgnoreCase(Kind kind, String name);

        /** Row lock: two nurses taking the last units cannot both succeed. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select i from Item i where i.id = :id")
        Optional<Item> lock(Long id);
    }

    public interface Movements extends JpaRepository<Movement, Long> {
        List<Movement> findTop100ByItemIdOrderByAtDesc(Long itemId);

        List<Movement> findByAtBetweenOrderByAtDesc(Instant from, Instant to);

        List<Movement> findTop200ByOrderByAtDesc();
    }

    public interface Suppliers extends JpaRepository<Supplier, Long> {
        List<Supplier> findAllByOrderByKindAscNameAsc();
    }

    public interface Orders extends JpaRepository<PurchaseOrder, Long> {
        List<PurchaseOrder> findByStatusInOrderByRequestedAtDesc(Collection<PurchaseOrder.Status> statuses);

        List<PurchaseOrder> findAllByOrderByRequestedAtDesc();

        long countByStatus(PurchaseOrder.Status status);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select o from PurchaseOrder o where o.id = :id")
        Optional<PurchaseOrder> lock(Long id);
    }
}
