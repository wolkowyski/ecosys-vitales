package ar.edu.utn.frre.vitales.billing;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.users.AppUser;

/** Monthly fees: issuing them, charging them and the CUS "Consultar sistema de finanzas" (from a start date). */
@Service
public class BillingService {

    public record MonthRow(String month, BigDecimal income, BigDecimal expenses) {
        MonthRow plus(BigDecimal moreIncome, BigDecimal moreExpenses) {
            return new MonthRow(month, income.add(moreIncome), expenses.add(moreExpenses));
        }
    }

    public record Finance(LocalDate from, BigDecimal income, BigDecimal expenses, BigDecimal balance,
                          BigDecimal pendingFees, long pendingInvoices, List<MonthRow> months) {}

    private final FeeInvoiceRepository invoices;
    private final InventoryRepositories.Orders orders;
    private final AuditService audit;
    private final Clock clock;

    public BillingService(FeeInvoiceRepository invoices, InventoryRepositories.Orders orders, AuditService audit,
                          Clock clock) {
        this.invoices = invoices;
        this.orders = orders;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * Fees of one month. The ones of the active residents are issued the first time the month is opened, up to the
     * next one, which some families pay in advance; looking further ahead does not issue anything.
     */
    @Transactional
    public List<FeeInvoice> ofMonth(YearMonth month) {
        if (!month.isAfter(YearMonth.now(clock).plusMonths(1))) {
            invoices.issue(month.atDay(1), month.plusMonths(1).atDay(1));
        }
        return invoices.findByPeriod(month.atDay(1));
    }

    /** CUS "Cobrar residente". The invoice row is locked so it cannot be charged twice. */
    @Transactional
    public FeeInvoice pay(AppUser user, Long id, FeeInvoice.Method method) {
        FeeInvoice fee = invoices.lock(id).orElseThrow(() -> ApiException.notFound("Factura"));
        if (fee.getStatus() == FeeInvoice.Status.PAID) {
            throw ApiException.conflict("Esa cuota ya estaba cobrada");
        }
        fee.pay(method, user.getId(), clock.instant());
        audit.record(user.getId(), "pay", "fee_invoice", id, Map.of("method", method, "amount", fee.getAmount()));
        return fee;
    }

    /** Income (fees) and expenses (received orders) since a date, month by month. */
    @Transactional(readOnly = true)
    public Finance since(LocalDate from) {
        Instant start = from.atStartOfDay(clock.getZone()).toInstant();
        TreeMap<YearMonth, MonthRow> months = new TreeMap<>();
        for (FeeInvoice fee : invoices.paidBetween(start, clock.instant())) {
            add(months, fee.getPaidAt(), fee.getAmount(), BigDecimal.ZERO);
        }
        for (InventoryRepositories.Amount order : orders.spentSince(start)) {
            add(months, order.getAt(), BigDecimal.ZERO, order.getAmount());
        }
        MonthRow total = new MonthRow("total", BigDecimal.ZERO, BigDecimal.ZERO);
        for (MonthRow m : months.values()) {
            total = total.plus(m.income(), m.expenses());
        }
        FeeInvoiceRepository.Pending pending = invoices.pendingUpTo(YearMonth.now(clock).atDay(1));
        return new Finance(from, total.income(), total.expenses(), total.income().subtract(total.expenses()),
                pending.getAmount(), pending.getInvoices(), List.copyOf(months.values()));
    }

    private void add(Map<YearMonth, MonthRow> months, Instant at, BigDecimal income, BigDecimal expenses) {
        YearMonth month = YearMonth.from(at.atZone(clock.getZone()));
        MonthRow empty = new MonthRow(month.toString(), BigDecimal.ZERO, BigDecimal.ZERO);
        months.put(month, months.getOrDefault(month, empty).plus(income, expenses));
    }
}
