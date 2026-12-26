package ar.edu.utn.frre.vitales.reports;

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
import java.util.stream.Stream;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.billing.FeeInvoice;
import ar.edu.utn.frre.vitales.billing.FeeInvoiceRepository;
import ar.edu.utn.frre.vitales.common.CountById;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.medical.MedicalRepositories;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.residents.Room;
import ar.edu.utn.frre.vitales.users.AppUserRepository;

/** Occupancy, admissions, medication, staff activity and fees of a period. The database adds everything up. */
@Service
public class SummaryService {

    public record Kpis(int beds, int occupiedBeds, int activeResidents, int pendingReview, int admissions,
                       int discharges, BigDecimal feesCollected, BigDecimal feesPending, long careNotes,
                       long ordersReceived) {}
    public record MonthCount(String month, int admissions, int discharges) {}
    public record MedicineUse(String item, long units, String unit) {}
    public record StaffActivity(String name, String role, long careNotes, long medicationGiven) {}
    public record AgeGroup(String group, long residents) {}
    public record Summary(LocalDate from, LocalDate to, Kpis kpis, List<MonthCount> admissionsByMonth,
                          List<MedicineUse> medicationUse, List<StaffActivity> staffActivity,
                          List<AgeGroup> ageGroups) {}

    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Rooms rooms;
    private final InventoryRepositories.Movements movements;
    private final InventoryRepositories.Items items;
    private final InventoryRepositories.Orders orders;
    private final MedicalRepositories.CareNotes careNotes;
    private final FeeInvoiceRepository invoices;
    private final AppUserRepository users;
    private final Clock clock;

    public SummaryService(ResidentRepositories.Residents residents, ResidentRepositories.Rooms rooms,
                          InventoryRepositories.Movements movements, InventoryRepositories.Items items,
                          InventoryRepositories.Orders orders, MedicalRepositories.CareNotes careNotes,
                          FeeInvoiceRepository invoices, AppUserRepository users, Clock clock) {
        this.residents = residents;
        this.rooms = rooms;
        this.movements = movements;
        this.items = items;
        this.orders = orders;
        this.careNotes = careNotes;
        this.invoices = invoices;
        this.users = users;
        this.clock = clock;
    }

    /** Both days are included. */
    @Transactional(readOnly = true)
    public Summary between(LocalDate from, LocalDate to) {
        Instant start = from.atStartOfDay(clock.getZone()).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        List<Resident> all = residents.findAll();
        List<Resident> living = all.stream().filter(r -> r.getStatus() != Resident.Status.DISCHARGED).toList();
        int pendingReview = (int) living.stream().filter(r -> r.getStatus() == Resident.Status.PENDING_REVIEW).count();
        List<MonthCount> months = admissionsByMonth(all, from, to);
        List<StaffActivity> staff = staffActivity(start, end);
        BigDecimal collected = invoices.paidBetween(start, end).stream().map(FeeInvoice::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Kpis kpis = new Kpis(rooms.findAll().stream().mapToInt(Room::getBeds).sum(), living.size(),
                living.size() - pendingReview, pendingReview, months.stream().mapToInt(MonthCount::admissions).sum(),
                months.stream().mapToInt(MonthCount::discharges).sum(), collected,
                invoices.pendingUpTo(YearMonth.from(to).atDay(1)).getAmount(),
                staff.stream().mapToLong(StaffActivity::careNotes).sum(), orders.receivedBetween(start, end));
        return new Summary(from, to, kpis, months, medicationUse(start, end), staff, ageGroups(living));
    }

    private static List<MonthCount> admissionsByMonth(List<Resident> all, LocalDate from, LocalDate to) {
        Map<YearMonth, Long> admissions = countByMonth(all.stream().map(Resident::getAdmittedOn), from, to);
        Map<YearMonth, Long> discharges = countByMonth(all.stream().map(Resident::getDischargedOn), from, to);
        return Stream.iterate(YearMonth.from(from), m -> !m.isAfter(YearMonth.from(to)), m -> m.plusMonths(1))
                .map(m -> new MonthCount(m.toString(), admissions.getOrDefault(m, 0L).intValue(),
                        discharges.getOrDefault(m, 0L).intValue())).toList();
    }

    private static Map<YearMonth, Long> countByMonth(Stream<LocalDate> days, LocalDate from, LocalDate to) {
        return days.filter(d -> d != null && !d.isBefore(from) && !d.isAfter(to))
                .collect(Collectors.groupingBy(YearMonth::from, Collectors.counting()));
    }

    private List<MedicineUse> medicationUse(Instant start, Instant end) {
        Map<Long, Item> itemById = items.findAll().stream().collect(Collectors.toMap(Item::getId, Function.identity()));
        return movements.medicationUsed(start, end, Limit.of(10)).stream().map(use -> {
            Item item = itemById.get(use.getId());
            return new MedicineUse(item.getName(), use.getTotal(), item.getUnit());
        }).toList();
    }

    private List<StaffActivity> staffActivity(Instant start, Instant end) {
        Map<Long, Long> notes = CountById.toMap(careNotes.notesByAuthor(start, end));
        Map<Long, Long> medicines = CountById.toMap(movements.medicationByUser(start, end));
        return users.findAll().stream().filter(u -> notes.containsKey(u.getId()) || medicines.containsKey(u.getId()))
                .map(u -> new StaffActivity(u.getFullName(), u.getRole().label(), notes.getOrDefault(u.getId(), 0L),
                        medicines.getOrDefault(u.getId(), 0L)))
                .sorted(Comparator.comparingLong(StaffActivity::careNotes).reversed()).toList();
    }

    private List<AgeGroup> ageGroups(List<Resident> living) {
        LocalDate today = LocalDate.now(clock);
        Map<String, Long> count = living.stream().collect(Collectors.groupingBy(r -> {
            int age = r.ageOn(today);
            return age < 70 ? "Menos de 70" : age < 80 ? "70 a 79" : age < 90 ? "80 a 89" : "90 o más";
        }, Collectors.counting()));
        return Stream.of("Menos de 70", "70 a 79", "80 a 89", "90 o más")
                .map(group -> new AgeGroup(group, count.getOrDefault(group, 0L))).toList();
    }
}
