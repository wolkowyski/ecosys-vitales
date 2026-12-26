package ar.edu.utn.frre.vitales.notifications;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frre.vitales.agenda.AgendaRepositories;
import ar.edu.utn.frre.vitales.billing.FeeInvoiceRepository;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.inventory.InventoryService;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.ChangeRequest;
import ar.edu.utn.frre.vitales.medical.MedicalRepositories;
import ar.edu.utn.frre.vitales.nutrition.NutritionRepositories;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.security.Role;

/**
 * Automatic reminders, created at most once per day and topic: low or expiring stock, special
 * diets without tomorrow's menu (RSW 1.3.5), clinical changes and orders waiting for approval
 * (RSW 1.5.1), residents to confirm, overdue fees and tomorrow's appointments.
 */
@Service
public class AlertService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final NotificationService notifications;
    private final InventoryService inventory;
    private final InventoryRepositories.Items items;
    private final InventoryRepositories.Orders orders;
    private final NutritionRepositories.Diets diets;
    private final MedicalRepositories.ChangeRequests changeRequests;
    private final ResidentRepositories.Residents residents;
    private final FeeInvoiceRepository invoices;
    private final AgendaRepositories.Appointments appointments;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final AtomicReference<Instant> lastRun = new AtomicReference<>(Instant.EPOCH);

    public AlertService(NotificationService notifications, InventoryService inventory,
                        InventoryRepositories.Items items, InventoryRepositories.Orders orders,
                        NutritionRepositories.Diets diets, MedicalRepositories.ChangeRequests changeRequests,
                        ResidentRepositories.Residents residents, FeeInvoiceRepository invoices,
                        AgendaRepositories.Appointments appointments, TransactionTemplate tx, Clock clock) {
        this.notifications = notifications;
        this.inventory = inventory;
        this.items = items;
        this.orders = orders;
        this.diets = diets;
        this.changeRequests = changeRequests;
        this.residents = residents;
        this.invoices = invoices;
        this.appointments = appointments;
        this.tx = tx;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 7 * * *", zone = "${vitales.time-zone}")
    public void run() {
        lastRun.set(clock.instant());
        tx.executeWithoutResult(s -> remind(LocalDate.now(clock)));
    }

    /** Called when someone opens the notifications; runs at most every ten minutes. */
    public void syncIfStale() {
        if (Duration.between(lastRun.get(), clock.instant()).toMinutes() >= 10) {
            run();
        }
    }

    private void remind(LocalDate today) {
        LocalDate tomorrow = today.plusDays(1);
        for (Item item : items.findAll()) {
            inventory.warnIfLow(item);
            if (item.expiring(today)) {
                notifications.toRolesOnce(List.of(item.getKind().head()), "expiring", item.getName()
                                + (item.getExpiresOn().isBefore(today) ? " venció el " : " vence el ")
                                + item.getExpiresOn().format(DAY),
                        item.getQuantity() + " " + item.getUnit() + " en el inventario.", "/inventario",
                        "expiring:" + item.getId() + ":" + today);
            }
        }
        List<String> withoutMenu = diets.specialInUseWithoutMenu(tomorrow); // RSW 1.3.5
        if (!withoutMenu.isEmpty()) {
            notifications.toRolesOnce(List.of(Role.HEAD_NURSE, Role.HEAD_COOK), "menu_missing",
                    "Faltan menús para mañana: " + String.join(", ", withoutMenu),
                    "Hay residentes con estas dietas especiales y todavía no se cargó su menú.", "/alimentacion",
                    "menu_missing:" + tomorrow);
        }
        remindIfAny(changeRequests.countByStatus(ChangeRequest.Status.PENDING), "clinical_approval",
                "%d cambio(s) clínico(s) esperan aprobación", "/aprobaciones", "pending_changes:" + today,
                Role.MANAGER, Role.HEAD_NURSE);
        remindIfAny(orders.countByStatus(PurchaseOrder.Status.PENDING_APPROVAL), "order_approval",
                "%d pedido(s) a proveedores esperan tu aprobación", "/pedidos", "pending_orders:" + today, Role.MANAGER);
        remindIfAny(residents.countByStatus(Resident.Status.PENDING_REVIEW), "resident_review",
                "%d residente(s) nuevo(s) para revisar y confirmar", "/residentes?estado=pending",
                "pending_residents:" + today, Role.MANAGER);
        remindIfAny(invoices.pendingUpTo(YearMonth.from(today).minusMonths(1).atDay(1)).getInvoices(), "fees_overdue",
                "%d cuota(s) de meses anteriores sin cobrar", "/cuotas", "fees_overdue:" + today,
                Role.ADMINISTRATIVE, Role.RECEPTIONIST);
        remindIfAny(appointments.scheduledBetween(tomorrow.atStartOfDay(clock.getZone()).toInstant(),
                        tomorrow.plusDays(1).atStartOfDay(clock.getZone()).toInstant()), "appointments_tomorrow",
                "Mañana hay %d turno(s) médico(s)", "/agenda", "appointments:" + tomorrow,
                Role.HEAD_NURSE, Role.RECEPTIONIST);
    }

    private void remindIfAny(long count, String kind, String title, String link, String key, Role... roles) {
        if (count > 0) {
            notifications.toRolesOnce(List.of(roles), kind, title.formatted(count), null, link, key);
        }
    }
}
