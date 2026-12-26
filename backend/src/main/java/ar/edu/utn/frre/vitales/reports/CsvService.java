package ar.edu.utn.frre.vitales.reports;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Appointment;
import ar.edu.utn.frre.vitales.agenda.AgendaRepositories;
import ar.edu.utn.frre.vitales.billing.FeeInvoice;
import ar.edu.utn.frre.vitales.billing.FeeInvoiceRepository;
import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.users.AppUser;

/** Tables to download: CSV with ';', decimal comma and BOM, which Excel in Spanish opens in columns. */
@Service
public class CsvService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");
    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** The same words as the screens. */
    private static final Map<Enum<?>, String> LABELS = Map.ofEntries(
            Map.entry(Resident.Status.ACTIVE, "Alojado"), Map.entry(Resident.Status.PENDING_REVIEW, "Falta confirmar"),
            Map.entry(Resident.Status.DISCHARGED, "Egresado"), Map.entry(FeeInvoice.Status.PENDING, "Pendiente"),
            Map.entry(FeeInvoice.Status.PAID, "Pagada"), Map.entry(FeeInvoice.Method.CASH, "Efectivo"),
            Map.entry(FeeInvoice.Method.TRANSFER, "Transferencia"), Map.entry(FeeInvoice.Method.DEBIT, "Débito"),
            Map.entry(FeeInvoice.Method.CREDIT, "Crédito"), Map.entry(Appointment.Status.SCHEDULED, "Programado"),
            Map.entry(Appointment.Status.DONE, "Realizado"), Map.entry(Appointment.Status.CANCELLED, "Cancelado"));

    private final ResidentRepositories.Residents residents;
    private final InventoryRepositories.Items items;
    private final FeeInvoiceRepository invoices;
    private final AgendaRepositories.Appointments appointments;
    private final AuditService audit;
    private final Clock clock;

    public CsvService(ResidentRepositories.Residents residents, InventoryRepositories.Items items,
                      FeeInvoiceRepository invoices, AgendaRepositories.Appointments appointments, AuditService audit,
                      Clock clock) {
        this.residents = residents;
        this.items = items;
        this.invoices = invoices;
        this.appointments = appointments;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional // not read-only: every export is written to the audit log
    public String export(AppUser user, String kind) {
        Stream<String> rows = switch (kind) {
            case "residents" -> residents();
            case "inventory" -> inventory();
            case "fees" -> fees();
            case "appointments" -> appointments();
            default -> throw ApiException.notFound("Informe");
        };
        audit.record(user.getId(), "export", "report", null, Map.of("kind", kind));
        return "\uFEFF" + rows.collect(Collectors.joining("\r\n", "", "\r\n"));
    }

    private Stream<String> residents() {
        return Stream.concat(Stream.of(row("Apellido", "Nombre", "DNI", "Habitación", "Ingreso", "Estado", "Baja", "Cuota")),
                residents.findAll().stream().sorted(Comparator.comparing(Resident::getLastName))
                        .map(r -> row(r.getLastName(), r.getFirstName(), r.getDni(), r.roomNumber(), r.getAdmittedOn(),
                                r.getStatus(), r.getDischargedOn(), r.getMonthlyFee())));
    }

    private Stream<String> inventory() {
        return Stream.concat(Stream.of(row("Tipo", "Artículo", "Cantidad", "Unidad", "Mínimo", "Vence")),
                items.findAllByOrderByKindAscNameAsc().stream().map(i -> row(i.getKind().label(), i.getName(),
                        i.getQuantity(), i.getUnit(), i.getMinQuantity(), i.getExpiresOn())));
    }

    private Stream<String> fees() {
        Map<Long, String> names = residentNames();
        return Stream.concat(Stream.of(row("Período", "Residente", "Importe", "Estado", "Pagada", "Medio")),
                invoices.findAll().stream().sorted(Comparator.comparing(FeeInvoice::getPeriod).reversed())
                        .map(f -> row(f.getPeriod().format(MONTH), names.get(f.getResidentId()), f.getAmount(),
                                f.getStatus(), f.getPaidAt() == null ? null : LocalDate.ofInstant(f.getPaidAt(), clock.getZone()),
                                f.getMethod())));
    }

    private Stream<String> appointments() {
        Map<Long, String> names = residentNames();
        return Stream.concat(Stream.of(row("Fecha y hora", "Residente", "Motivo", "Estado")),
                appointments.findAll().stream().sorted(Comparator.comparing(Appointment::getStartsAt))
                        .map(a -> row(a.getStartsAt(), names.get(a.getResidentId()), a.getReason(), a.getStatus())));
    }

    private Map<Long, String> residentNames() {
        return residents.findAll().stream().collect(Collectors.toMap(Resident::getId, Resident::fullName));
    }

    private String row(Object... values) {
        return Arrays.stream(values).map(this::cell).collect(Collectors.joining(";"));
    }

    private String cell(Object value) {
        String text = switch (value) {
            case null -> "";
            case BigDecimal amount -> amount.toPlainString().replace('.', ',');
            case Enum<?> name -> LABELS.get(name);
            case Instant at -> at.atZone(clock.getZone()).format(MINUTE);
            default -> value.toString();
        };
        if (value instanceof String && !text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text; // Excel would run it as a formula
        }
        return text.matches("(?s).*[;\"\r\n].*") ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }
}
