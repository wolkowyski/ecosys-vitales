package ar.edu.utn.frre.vitales.notifications;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frre.vitales.agenda.AgendaController;
import ar.edu.utn.frre.vitales.billing.BillingController;
import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Kind;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.ChangeRequest;
import ar.edu.utn.frre.vitales.medical.MedicalRepositories;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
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

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final NotificationService notifications;
    private final InventoryRepositories.Items items;
    private final InventoryRepositories.Orders orders;
    private final NutritionRepositories.Diets diets;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final NutritionRepositories.Menus menus;
    private final MedicalRepositories.ChangeRequests changeRequests;
    private final ResidentRepositories.Residents residents;
    private final BillingController.Invoices invoices;
    private final AgendaController.Appointments appointments;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final ZoneId zone;
    private final AtomicReference<Instant> lastRun = new AtomicReference<>(Instant.EPOCH);

    public AlertService(NotificationService notifications, InventoryRepositories.Items items,
                        InventoryRepositories.Orders orders, NutritionRepositories.Diets diets,
                        NutritionRepositories.ResidentDiets residentDiets, NutritionRepositories.Menus menus,
                        MedicalRepositories.ChangeRequests changeRequests, ResidentRepositories.Residents residents,
                        BillingController.Invoices invoices, AgendaController.Appointments appointments,
                        TransactionTemplate tx, AppProperties properties, Clock clock) {
        this.notifications = notifications;
        this.items = items;
        this.orders = orders;
        this.diets = diets;
        this.residentDiets = residentDiets;
        this.menus = menus;
        this.changeRequests = changeRequests;
        this.residents = residents;
        this.invoices = invoices;
        this.appointments = appointments;
        this.tx = tx;
        this.clock = clock;
        this.zone = ZoneId.of(properties.timeZone());
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 7 * * *", zone = "America/Argentina/Buenos_Aires")
    public void run() {
        try {
            tx.executeWithoutResult(s -> sync());
            lastRun.set(clock.instant());
        } catch (DataIntegrityViolationException e) {
            log.debug("Alerts created concurrently by another request", e);
        }
    }

    /** Called when someone opens the notifications; runs at most every ten minutes. */
    public void syncIfStale() {
        if (Duration.between(lastRun.get(), clock.instant()).toMinutes() >= 10) {
            run();
        }
    }

    void sync() {
        LocalDate today = LocalDate.now(clock);
        String day = today.toString();

        for (Item item : items.findAll()) {
            List<Role> roles = item.getKind() == Kind.MEDICATION ? List.of(Role.HEAD_NURSE) : List.of(Role.HEAD_COOK);
            if (item.low()) {
                notifications.toRoles(roles, "low_stock", "Stock bajo: " + item.getName(),
                        "Quedan " + item.getQuantity() + " " + item.getUnit() + " (mínimo " + item.getMinQuantity() + ").",
                        "/inventario", "low_stock:" + item.getId() + ":" + day);
            }
            if (item.getExpiresOn() != null && item.getQuantity() > 0 && !item.getExpiresOn().isAfter(today.plusDays(30))) {
                notifications.toRoles(roles, "expiring", item.getName() + " vence el " + item.getExpiresOn(),
                        item.getQuantity() + " " + item.getUnit() + " en el inventario.", "/inventario",
                        "expiring:" + item.getId() + ":" + day);
            }
        }

        // RSW 1.3.5: special diets that still have no menu for tomorrow.
        LocalDate tomorrow = today.plusDays(1);
        List<Long> active = residents.findByStatusInOrderByLastNameAscFirstNameAsc(
                List.of(Resident.Status.ACTIVE, Resident.Status.PENDING_REVIEW)).stream().map(Resident::getId).toList();
        Set<Long> dietsInUse = residentDiets.findByEndDateIsNullAndResidentIdIn(active).stream()
                .map(d -> d.getDietId()).collect(Collectors.toSet());
        Map<Long, DietType> dietById = diets.findAll().stream().collect(Collectors.toMap(DietType::getId, d -> d));
        List<String> missing = dietsInUse.stream().map(dietById::get).filter(DietType::isSpecial)
                .filter(d -> !menus.existsByDietIdAndDay(d.getId(), tomorrow)).map(DietType::getName).sorted().toList();
        if (!missing.isEmpty()) {
            notifications.toRoles(List.of(Role.HEAD_NURSE, Role.HEAD_COOK), "menu_missing",
                    "Faltan menús para mañana: " + String.join(", ", missing),
                    "Hay residentes con estas dietas especiales y todavía no se cargó su menú.", "/alimentacion",
                    "menu_missing:" + tomorrow);
        }

        long pendingChanges = changeRequests.countByStatus(ChangeRequest.Status.PENDING);
        if (pendingChanges > 0) {
            notifications.toRoles(List.of(Role.MANAGER, Role.HEAD_NURSE), "clinical_approval",
                    pendingChanges + " cambio(s) clínico(s) esperan aprobación", null, "/aprobaciones",
                    "pending_changes:" + day);
        }
        long pendingOrders = orders.countByStatus(PurchaseOrder.Status.PENDING_APPROVAL);
        if (pendingOrders > 0) {
            notifications.toRoles(List.of(Role.MANAGER), "order_approval", pendingOrders
                    + " pedido(s) a proveedores esperan tu aprobación", null, "/pedidos", "pending_orders:" + day);
        }
        long toConfirm = residents.findByStatusInOrderByLastNameAscFirstNameAsc(List.of(Resident.Status.PENDING_REVIEW))
                .size();
        if (toConfirm > 0) {
            notifications.toRoles(List.of(Role.MANAGER), "resident_review", toConfirm
                    + " residente(s) nuevo(s) para revisar y confirmar", null, "/residentes?estado=pending",
                    "pending_residents:" + day);
        }
        long overdue = invoices.findByStatusAndPeriodLessThanEqual(BillingController.FeeInvoice.Status.PENDING,
                YearMonth.now(clock).minusMonths(1).atDay(1)).size();
        if (overdue > 0) {
            notifications.toRoles(List.of(Role.ADMINISTRATIVE, Role.RECEPTIONIST), "fees_overdue",
                    overdue + " cuota(s) de meses anteriores sin cobrar", null, "/cuotas", "fees_overdue:" + day);
        }
        Instant from = tomorrow.atStartOfDay(zone).toInstant();
        long tomorrowAppointments = appointments.findByStartsAtBetweenOrderByStartsAtAsc(from,
                from.plus(Duration.ofDays(1))).size();
        if (tomorrowAppointments > 0) {
            notifications.toRoles(List.of(Role.HEAD_NURSE, Role.RECEPTIONIST), "appointments_tomorrow",
                    "Mañana hay " + tomorrowAppointments + " turno(s) médico(s)", null, "/agenda",
                    "appointments:" + tomorrow);
        }
    }
}
