package ar.edu.utn.frre.vitales.billing;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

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

import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.UserNames;

/** Monthly fees and finances. */
@RestController
@RequestMapping("/api")
public class BillingController {

    public record InvoiceOut(Long id, Long residentId, String resident, String room, LocalDate period, BigDecimal amount,
                             String status, Instant paidAt, String method, String receivedBy) {}
    public record Pay(@NotNull FeeInvoice.Method method) {}

    private final BillingService service;
    private final FeeInvoiceRepository invoices;
    private final ResidentRepositories.Residents residents;
    private final CurrentUser current;
    private final UserNames names;
    private final Clock clock;

    public BillingController(BillingService service, FeeInvoiceRepository invoices,
                             ResidentRepositories.Residents residents, CurrentUser current, UserNames names,
                             Clock clock) {
        this.service = service;
        this.invoices = invoices;
        this.residents = residents;
        this.current = current;
        this.names = names;
        this.clock = clock;
    }

    @GetMapping("/fees")
    @PreAuthorize("hasAuthority('billing.read')")
    @Transactional
    public List<InvoiceOut> fees(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return out(service.ofMonth(month == null ? YearMonth.now(clock) : month)).stream()
                .sorted(Comparator.comparing(InvoiceOut::resident, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @GetMapping("/residents/{id}/fees")
    @PreAuthorize("hasAuthority('billing.read')")
    @Transactional(readOnly = true)
    public List<InvoiceOut> ofResident(@PathVariable Long id) {
        return out(invoices.findByResidentIdOrderByPeriodDesc(id));
    }

    @PostMapping("/fees/{id}/pay")
    @PreAuthorize("hasAuthority('billing.charge')")
    @Transactional
    public InvoiceOut pay(@PathVariable Long id, @Valid @RequestBody Pay body) {
        return out(List.of(service.pay(current.get(), id, body.method()))).getFirst();
    }

    @GetMapping("/finance")
    @PreAuthorize("hasAuthority('finance.read')")
    public BillingService.Finance finance(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from) {
        return service.since(from);
    }

    private List<InvoiceOut> out(List<FeeInvoice> fees) {
        Map<Long, Resident> residentById = residents.findAllById(fees.stream().map(FeeInvoice::getResidentId)
                .distinct().toList()).stream().collect(Collectors.toMap(Resident::getId, Function.identity()));
        Map<Long, String> userNames = names.all();
        return fees.stream().map(f -> {
            Resident r = residentById.get(f.getResidentId());
            return new InvoiceOut(f.getId(), r.getId(), r.listName(), r.roomNumber(), f.getPeriod(), f.getAmount(),
                    f.getStatus().name(), f.getPaidAt(), f.getMethod() == null ? null : f.getMethod().name(),
                    userNames.get(f.getReceivedBy()));
        }).toList();
    }
}
