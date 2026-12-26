package ar.edu.utn.frre.vitales.inventory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.common.CountById;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Kind;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Movement;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Supplier;

public final class InventoryRepositories {

    private InventoryRepositories() {
    }

    /** Money at a moment. */
    public interface Amount {
        Instant getAt();

        BigDecimal getAmount();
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

        List<Movement> findTop200ByOrderByAtDesc();

        /** Units used of each medicine. */
        @Query("""
                select m.itemId as id, sum(-m.quantity) as total from Movement m join Item i on i.id = m.itemId
                where m.reason = 'CONSUMPTION' and i.kind = 'MEDICATION' and m.at >= :from and m.at < :to
                group by m.itemId order by sum(m.quantity)""")
        List<CountById> medicationUsed(Instant from, Instant to, Limit limit);

        /** How many times each person gave a medicine. */
        @Query("""
                select m.userId as id, count(m) as total from Movement m join Item i on i.id = m.itemId
                where m.reason = 'CONSUMPTION' and i.kind = 'MEDICATION' and m.at >= :from and m.at < :to
                group by m.userId""")
        List<CountById> medicationByUser(Instant from, Instant to);
    }

    public interface Suppliers extends JpaRepository<Supplier, Long> {
        List<Supplier> findAllByOrderByKindAscNameAsc();
    }

    public interface Orders extends JpaRepository<PurchaseOrder, Long> {
        List<PurchaseOrder> findByStatusInOrderByRequestedAtDesc(Collection<PurchaseOrder.Status> statuses,
                                                                 Pageable page);

        long countByStatus(PurchaseOrder.Status status);

        @Query("select count(o) from PurchaseOrder o where o.receivedAt >= :from and o.receivedAt < :to")
        long receivedBetween(Instant from, Instant to);

        /** What each received order cost, counting only what arrived. */
        @Query("""
                select o.receivedAt as at, sum(l.unitPrice * l.quantity) as amount
                from PurchaseOrder o join o.lines l
                where o.receivedAt >= :from and l.obtained = true and l.unitPrice is not null
                group by o.id, o.receivedAt""")
        List<Amount> spentSince(Instant from);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select o from PurchaseOrder o where o.id = :id")
        Optional<PurchaseOrder> lock(Long id);
    }
}
