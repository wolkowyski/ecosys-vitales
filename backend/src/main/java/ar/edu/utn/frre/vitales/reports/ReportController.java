package ar.edu.utn.frre.vitales.reports;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.agenda.AgendaController;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities;
import ar.edu.utn.frre.vitales.billing.BillingController;
import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Movement;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.CareNote;
import ar.edu.utn.frre.vitales.medical.MedicalRepositories;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.residents.Room;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.AppUserRepository;

/**
 * RU6 and CUS "Consultar / Generar informes y estadísticas": occupancy, admissions, medication
 * use, staff activity, orders and fees. Every table can be downloaded as CSV (opens in Excel).
 */
@RestController
@RequestMapping("/api/reports")
@PreAuthorize("hasAuthority('reports.read')")
public class ReportController {

    public record Kpis(int beds, int occupiedBeds, int activeResidents, int pendingReview, int admissions,
                       int discharges, BigDecimal feesCollected, BigDecimal feesPending, int careNotes,
                       int ordersReceived) {}
    public record MonthCount(String month, int admissions, int discharges) {}
    public record Summary(LocalDate from, LocalDate to, Kpis kpis, List<MonthCount> admissionsByMonth,
                          List<Map<String, Object>> medicationUse, List<Map<String, Object>> staffActivity,
                          List<Map<String, Object>> ageGroups) {}
    public record Table(String title, List<String> columns, List<List<Object>> rows) {}

    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Rooms rooms;
    private final InventoryRepositories.Movements movements;
    private final InventoryRepositories.Items items;
    private final InventoryRepositories.Orders orders;
    private final MedicalRepositories.CareNotes careNotes;
    private final BillingController.Invoices invoices;
    private final AgendaController.Appointments appointments;
    private final AppUserRepository users;
    private final CurrentUser current;
    private final AuditService audit;
    private final ZoneId zone;
    private final Clock clock;

    public ReportController(ResidentRepositories.Residents residents, ResidentRepositories.Rooms rooms,
                            InventoryRepositories.Movements movements, InventoryRepositories.Items items,
                            InventoryRepositories.Orders orders, MedicalRepositories.CareNotes careNotes,
                            BillingController.Invoices invoices, AgendaController.Appointments appointments,
                            AppUserRepository users, CurrentUser current, AuditService audit,
                            AppProperties properties, Clock clock) {
        this.residents = residents;
        this.rooms = rooms;
        this.movements = movements;
        this.items = items;
        this.orders = orders;
        this.careNotes = careNotes;
        this.invoices = invoices;
        this.appointments = appointments;
        this.users = users;
        this.current = current;
        this.audit = audit;
        this.zone = ZoneId.of(properties.timeZone());
        this.clock = clock;
    }

    @GetMapping("/summary")
    @Transactional(readOnly = true)
    public Summary summary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate t = to == null ? LocalDate.now(clock) : to;
        LocalDate f = from == null ? t.minusMonths(6).withDayOfMonth(1) : from;
        Instant start = f.atStartOfDay(zone).toInstant();
        Instant end = t.plusDays(1).atStartOfDay(zone).toInstant();
        List<Resident> all = residents.findAll();
        int beds = rooms.findAll().stream().mapToInt(Room::getBeds).sum();
        int occupied = (int) all.stream().filter(r -> r.getStatus() != Resident.Status.DISCHARGED).count();

        Map<String, int[]> byMonth = new LinkedHashMap<>();
        for (YearMonth m = YearMonth.from(f); !m.isAfter(YearMonth.from(t)); m = m.plusMonths(1)) {
            byMonth.put(m.toString(), new int[2]);
        }
        for (Resident r : all) {
            int[] in = byMonth.get(YearMonth.from(r.getAdmittedOn()).toString());
            if (in != null) in[0]++;
            if (r.getDischargedOn() != null) {
                int[] out = byMonth.get(YearMonth.from(r.getDischargedOn()).toString());
                if (out != null) out[1]++;
            }
        }
        List<MonthCount> months = byMonth.entrySet().stream()
                .map(e -> new MonthCount(e.getKey(), e.getValue()[0], e.getValue()[1])).toList();

        Map<Long, Item> itemById = items.findAll().stream().collect(Collectors.toMap(Item::getId, i -> i));
        List<Map<String, Object>> medicationUse = movements.findByAtBetweenOrderByAtDesc(start, end).stream()
                .filter(m -> m.getReason() == Movement.Reason.CONSUMPTION)
                .filter(m -> itemById.get(m.getItemId()).getKind().name().equals("MEDICATION"))
                .collect(Collectors.groupingBy(Movement::getItemId, Collectors.summingInt(m -> -m.getQuantity())))
                .entrySet().stream().sorted(Map.Entry.<Long, Integer>comparingByValue().reversed()).limit(10)
                .map(e -> Map.<String, Object>of("item", itemById.get(e.getKey()).getName(), "units", e.getValue(),
                        "unit", itemById.get(e.getKey()).getUnit()))
                .toList();

        List<CareNote> notes = careNotes.findAll().stream()
                .filter(n -> !n.getAt().isBefore(start) && n.getAt().isBefore(end)).toList();
        Map<Long, Long> notesByAuthor = notes.stream().collect(Collectors.groupingBy(CareNote::getAuthorId, Collectors.counting()));
        Map<Long, Long> consumptionByUser = movements.findByAtBetweenOrderByAtDesc(start, end).stream()
                .filter(m -> m.getReason() == Movement.Reason.CONSUMPTION)
                .collect(Collectors.groupingBy(Movement::getUserId, Collectors.counting()));
        List<Map<String, Object>> staff = users.findAll().stream()
                .filter(u -> notesByAuthor.containsKey(u.getId()) || consumptionByUser.containsKey(u.getId()))
                .map(u -> Map.<String, Object>of("name", u.getFullName(), "role", u.getRole().label(),
                        "careNotes", notesByAuthor.getOrDefault(u.getId(), 0L),
                        "medicationGiven", consumptionByUser.getOrDefault(u.getId(), 0L)))
                .sorted(Comparator.comparing(m -> -((Long) m.get("careNotes"))))
                .toList();

        LocalDate today = LocalDate.now(clock);
        Map<String, Long> ages = all.stream().filter(r -> r.getStatus() != Resident.Status.DISCHARGED)
                .collect(Collectors.groupingBy(r -> {
                    int age = java.time.Period.between(r.getBirthDate(), today).getYears();
                    return age < 70 ? "Menos de 70" : age < 80 ? "70 a 79" : age < 90 ? "80 a 89" : "90 o más";
                }, LinkedHashMap::new, Collectors.counting()));
        List<Map<String, Object>> ageGroups = List.of("Menos de 70", "70 a 79", "80 a 89", "90 o más").stream()
                .map(g -> Map.<String, Object>of("group", g, "residents", ages.getOrDefault(g, 0L))).toList();

        var feesInRange = invoices.findByPaidAtBetween(start, end);
        BigDecimal collected = feesInRange.stream().map(BillingController.FeeInvoice::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pending = invoices.findByStatusAndPeriodLessThanEqual(BillingController.FeeInvoice.Status.PENDING,
                YearMonth.from(t).atDay(1)).stream().map(BillingController.FeeInvoice::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int received = (int) orders.findAll().stream().filter(o -> o.getReceivedAt() != null
                && !o.getReceivedAt().isBefore(start) && o.getReceivedAt().isBefore(end)).count();

        Kpis kpis = new Kpis(beds, occupied, (int) all.stream().filter(r -> r.getStatus() == Resident.Status.ACTIVE).count(),
                (int) all.stream().filter(r -> r.getStatus() == Resident.Status.PENDING_REVIEW).count(),
                months.stream().mapToInt(MonthCount::admissions).sum(), months.stream().mapToInt(MonthCount::discharges).sum(),
                collected, pending, notes.size(), received);
        return new Summary(f, t, kpis, months, medicationUse, staff, ageGroups);
    }

    /** Tables for download (CSV with ';' and BOM so Excel in Spanish opens them in columns). */
    @GetMapping("/{kind}")
    @Transactional // not read-only: the export is written to the audit log
    public ResponseEntity<byte[]> csv(@PathVariable String kind) {
        AppUser user = current.get();
        Table table = switch (kind) {
            case "residents" -> residentsTable();
            case "inventory" -> inventoryTable();
            case "fees" -> feesTable();
            case "appointments" -> appointmentsTable();
            default -> throw ApiException.notFound("Informe");
        };
        audit.record(user.getId(), "export", "report", null, Map.of("kind", kind));
        StringBuilder out = new StringBuilder("﻿");
        out.append(String.join(";", table.columns())).append("\r\n");
        for (List<Object> row : table.rows()) {
            out.append(row.stream().map(ReportController::cell).collect(Collectors.joining(";"))).append("\r\n");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + kind + "-" + LocalDate.now(clock) + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(out.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String cell(Object value) {
        String text = value == null ? "" : value.toString();
        return text.contains(";") || text.contains("\"") || text.contains("\n")
                ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }

    private Table residentsTable() {
        List<List<Object>> rows = new ArrayList<>();
        for (Resident r : residents.findAll().stream().sorted(Comparator.comparing(Resident::getLastName)).toList()) {
            rows.add(List.of(r.getLastName(), r.getFirstName(), r.getDni(), r.getRoom() == null ? "" : r.getRoom().getNumber(),
                    r.getAdmittedOn(), r.getStatus().name(), r.getDischargedOn() == null ? "" : r.getDischargedOn(),
                    r.getMonthlyFee()));
        }
        return new Table("Residentes", List.of("Apellido", "Nombre", "DNI", "Habitación", "Ingreso", "Estado", "Baja",
                "Cuota"), rows);
    }

    private Table inventoryTable() {
        List<List<Object>> rows = items.findAllByOrderByKindAscNameAsc().stream()
                .map(i -> List.<Object>of(i.getKind().name(), i.getName(), i.getQuantity(), i.getUnit(), i.getMinQuantity(),
                        i.getExpiresOn() == null ? "" : i.getExpiresOn()))
                .toList();
        return new Table("Inventario", List.of("Tipo", "Artículo", "Cantidad", "Unidad", "Mínimo", "Vence"), rows);
    }

    private Table feesTable() {
        Map<Long, Resident> byId = residents.findAll().stream().collect(Collectors.toMap(Resident::getId, r -> r));
        List<List<Object>> rows = invoices.findAll().stream()
                .sorted(Comparator.comparing(BillingController.FeeInvoice::getPeriod).reversed())
                .map(f -> List.<Object>of(f.getPeriod().format(DateTimeFormatter.ofPattern("MM/yyyy")),
                        byId.get(f.getResidentId()).fullName(), f.getAmount(), f.getStatus().name(),
                        f.getPaidAt() == null ? "" : f.getPaidAt().atZone(zone).toLocalDate(),
                        f.getMethod() == null ? "" : f.getMethod().name()))
                .toList();
        return new Table("Cuotas", List.of("Período", "Residente", "Importe", "Estado", "Pagada", "Medio"), rows);
    }

    private Table appointmentsTable() {
        Map<Long, Resident> byId = residents.findAll().stream().collect(Collectors.toMap(Resident::getId, r -> r));
        List<List<Object>> rows = appointments.findAll().stream()
                .sorted(Comparator.comparing(AgendaEntities.Appointment::getStartsAt))
                .map(a -> List.<Object>of(a.getStartsAt().atZone(zone).toLocalDateTime(),
                        byId.get(a.getResidentId()).fullName(), a.getReason(), a.getStatus().name()))
                .toList();
        return new Table("Turnos", List.of("Fecha y hora", "Residente", "Motivo", "Estado"), rows);
    }
}
