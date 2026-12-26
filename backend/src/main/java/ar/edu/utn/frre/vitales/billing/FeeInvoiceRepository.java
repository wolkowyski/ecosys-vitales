package ar.edu.utn.frre.vitales.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface FeeInvoiceRepository extends JpaRepository<FeeInvoice, Long> {

    /** How many fees and how much money. */
    interface Pending {
        long getInvoices();

        BigDecimal getAmount();
    }

    List<FeeInvoice> findByPeriod(LocalDate period);

    List<FeeInvoice> findByResidentIdOrderByPeriodDesc(Long residentId);

    @Query("select f from FeeInvoice f where f.paidAt >= :from and f.paidAt < :to")
    List<FeeInvoice> paidBetween(Instant from, Instant to);

    @Query("""
            select count(f) as invoices, coalesce(sum(f.amount), 0) as amount from FeeInvoice f
            where f.status = 'PENDING' and f.period <= :last""")
    Pending pendingUpTo(LocalDate last);

    /** The fee of everybody who was living here that month and still does not have one. */
    @Modifying
    @Query(value = """
            insert into fee_invoice (resident_id, period, amount, status)
            select id, :period, monthly_fee, 'PENDING' from resident
            where status = 'ACTIVE' and admitted_on < :nextMonth
            on conflict (resident_id, period) do nothing""", nativeQuery = true)
    void issue(LocalDate period, LocalDate nextMonth);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from FeeInvoice f where f.id = :id")
    Optional<FeeInvoice> lock(Long id);
}
