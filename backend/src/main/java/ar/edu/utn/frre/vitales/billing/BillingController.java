package ar.edu.utn.frre.vitales.billing;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.LockModeType;
import jakarta.persistence.Table;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.UserNames;

/**
 * Monthly fees ("FACTURA DE CUOTA": monto total, fecha de pago, estado de cuota), the CUS
 * "Cobrar residente" and the CUS "Consultar sistema de finanzas" (from a start date).
 */
@RestController
@RequestMapping("/api")
public class BillingController {

    public enum Method { CASH, TRANSFER, DEBIT, CREDIT }

    @Entity(name = "FeeInvoice")
    @Table(name = "fee_invoice")
    public static class FeeInvoice {
        public enum Status { PENDING, PAID }

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "resident_id")
        private Long residentId;
        private LocalDate period;
        private BigDecimal amount;
        @Enumerated(EnumType.STRING)
        private Status status = Status.PENDING;
        @Column(name = "paid_at")
        private Instant paidAt;
        @Enumerated(EnumType.STRING)
        private Method method;
        @Column(name = "received_by")
        private Long receivedBy;

        protected FeeInvoice() {
        }

        public FeeInvoice(Long residentId, LocalDate period, BigDecimal amount) {
            this.residentId = residentId;
            this.period = period;
            this.amount = amount;
        }

        public Long getId() { return id; }
        public Long getResidentId() { return residentId; }
        public LocalDate getPeriod() { return period; }
        public BigDecimal getAmount() { return amount; }
        public Status getStatus() { return status; }
        public Instant getPaidAt() { return paidAt; }
        public Method getMethod() { return method; }
        public Long getReceivedBy() { return receivedBy; }

        public void pay(Method method, Long userId, Instant at) {
            this.status = Status.PAID;
            this.method = method;
            this.receivedBy = userId;
            this.paidAt = at;
        }
    }

    public interface Invoices extends JpaRepository<FeeInvoice, Long> {
        List<FeeInvoice> findByPeriodOrderByIdAsc(LocalDate period);

        List<FeeInvoice> findByResidentIdOrderByPeriodDesc(Long residentId);

        Optional<FeeInvoice> findByResidentIdAndPeriod(Long residentId, LocalDate period);

        List<FeeInvoice> findByPaidAtBetween(Instant from, Instant to);

        List<FeeInvoice> findByStatusAndPeriodLessThanEqual(FeeInvoice.Status status, LocalDate period);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select f from FeeInvoice f where f.id = :id")
        Optional<FeeInvoice> lock(Long id);
    }

    public record InvoiceOut(Long id, Long residentId, String resident, String room, LocalDate period, BigDecimal amount,
                             String status, Instant paidAt, String method, String receivedBy) {}
    public record Pay(@NotNull Method method) {}
    public record MonthRow(String month, BigDecimal income, BigDecimal expenses) {}
    public record Finance(LocalDate from, BigDecimal income, BigDecimal expenses, BigDecimal balance,
                          BigDecimal pendingFees, long pendingInvoices, List<MonthRow> months) {}

    private final Invoices invoices;
    private final ResidentRepositories.Residents residents;
    private final InventoryRepositories.Orders orders;
    private final CurrentUser current;
    private final UserNames names;
    private final AuditService audit;
    private final ZoneId zone;
    private final Clock clock;

    public BillingController(Invoices invoices, ResidentRepositories.Residents residents,
                             InventoryRepositories.Orders orders, CurrentUser current, UserNames names,
                             AuditService audit, AppProperties properties, Clock clock) {
        this.invoices = invoices;
        this.residents = residents;
        this.orders = orders;
        this.current = current;
        this.names = names;
        this.audit = audit;
        this.zone = ZoneId.of(properties.timeZone());
        this.clock = clock;
    }

    /** Fees of one month; the invoices of the active residents are issued the first time the month is opened. */
    @GetMapping("/fees")
    @PreAuthorize("hasAuthority('billing.read')")
    @Transactional
    public List<InvoiceOut> fees(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        LocalDate period = (month == null ? YearMonth.now(clock) : month).atDay(1);
        issue(period);
        Map<Long, String> userNames = names.all();
        return invoices.findByPeriodOrderByIdAsc(period).stream().map(f -> out(f, userNames))
                .sorted((a, b) -> a.resident().compareToIgnoreCase(b.resident())).toList();
    }

    void issue(LocalDate period) {
        for (Resident r : residents.findByStatusInOrderByLastNameAscFirstNameAsc(List.of(Resident.Status.ACTIVE))) {
            if (!r.getAdmittedOn().isAfter(period.plusMonths(1).minusDays(1))
                    && invoices.findByResidentIdAndPeriod(r.getId(), period).isEmpty()) {
                invoices.save(new FeeInvoice(r.getId(), period, r.getMonthlyFee()));
            }
        }
    }

    @GetMapping("/residents/{id}/fees")
    @PreAuthorize("hasAuthority('billing.read')")
    @Transactional(readOnly = true)
    public List<InvoiceOut> ofResident(@PathVariable Long id) {
        Map<Long, String> userNames = names.all();
        return invoices.findByResidentIdOrderByPeriodDesc(id).stream().map(f -> out(f, userNames)).toList();
    }

    /** CUS "Cobrar residente". The invoice row is locked so it cannot be charged twice. */
    @PostMapping("/fees/{id}/pay")
    @PreAuthorize("hasAuthority('billing.charge')")
    @Transactional
    public InvoiceOut pay(@PathVariable Long id, @Valid @RequestBody Pay body) {
        FeeInvoice f = invoices.lock(id).orElseThrow(() -> ApiException.notFound("Factura"));
        if (f.getStatus() == FeeInvoice.Status.PAID) {
            throw ApiException.conflict("Esa cuota ya estaba cobrada");
        }
        f.pay(body.method(), current.id(), clock.instant());
        audit.record(current.id(), "pay", "fee_invoice", id, Map.of("method", body.method(), "amount", f.getAmount()));
        return out(f, names.all());
    }

    /** CUS "Consultar sistema de finanzas": income (fees) and expenses (received orders) since a date. */
    @GetMapping("/finance")
    @PreAuthorize("hasAuthority('finance.read')")
    @Transactional(readOnly = true)
    public Finance finance(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = clock.instant();
        TreeMap<String, BigDecimal[]> byMonth = new TreeMap<>();
        BigDecimal income = BigDecimal.ZERO;
        for (FeeInvoice f : invoices.findByPaidAtBetween(start, end)) {
            income = income.add(f.getAmount());
            month(byMonth, f.getPaidAt())[0] = month(byMonth, f.getPaidAt())[0].add(f.getAmount());
        }
        BigDecimal expenses = BigDecimal.ZERO;
        for (PurchaseOrder o : orders.findByStatusInOrderByRequestedAtDesc(List.of(PurchaseOrder.Status.RECEIVED))) {
            if (o.getReceivedAt() != null && !o.getReceivedAt().isBefore(start)) {
                BigDecimal spent = o.getLines().stream().filter(l -> Boolean.TRUE.equals(l.getObtained())
                                && l.getUnitPrice() != null)
                        .map(l -> l.getUnitPrice().multiply(BigDecimal.valueOf(l.getQuantity())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                expenses = expenses.add(spent);
                month(byMonth, o.getReceivedAt())[1] = month(byMonth, o.getReceivedAt())[1].add(spent);
            }
        }
        List<FeeInvoice> pending = invoices.findByStatusAndPeriodLessThanEqual(FeeInvoice.Status.PENDING,
                YearMonth.now(clock).atDay(1));
        BigDecimal pendingTotal = pending.stream().map(FeeInvoice::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<MonthRow> months = new ArrayList<>();
        byMonth.forEach((m, v) -> months.add(new MonthRow(m, v[0], v[1])));
        return new Finance(from, income, expenses, income.subtract(expenses), pendingTotal, pending.size(), months);
    }

    private BigDecimal[] month(TreeMap<String, BigDecimal[]> byMonth, Instant at) {
        String key = YearMonth.from(at.atZone(zone)).toString();
        return byMonth.computeIfAbsent(key, k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
    }

    private InvoiceOut out(FeeInvoice f, Map<Long, String> userNames) {
        Resident r = residents.findById(f.getResidentId()).orElseThrow();
        return new InvoiceOut(f.getId(), r.getId(), r.getLastName() + ", " + r.getFirstName(),
                r.getRoom() == null ? "-" : r.getRoom().getNumber(), f.getPeriod(), f.getAmount(), f.getStatus().name(),
                f.getPaidAt(), f.getMethod() == null ? null : f.getMethod().name(), userNames.get(f.getReceivedBy()));
    }
}
