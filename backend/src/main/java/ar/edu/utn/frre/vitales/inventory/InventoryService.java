package ar.edu.utn.frre.vitales.inventory;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Kind;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Movement;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.OrderLine;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder.Status;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Supplier;
import ar.edu.utn.frre.vitales.notifications.NotificationService;
import ar.edu.utn.frre.vitales.residents.ClinicalAccess;
import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;

/**
 * RU8 / RU10 and the business use cases "Reabastecer medicamentos" and "Reabastecer alimentos":
 * <ol>
 * <li>The head nurse (medication) or the head cook (food) requests what is missing, with a
 * priority "leve" or "urgente" (RSW 1.9.4).</li>
 * <li>Administration chooses the supplier and the prices and sends it for approval.</li>
 * <li>The manager approves or rejects it (CUS "Aprobar/Rechazar pedido a proveedor").</li>
 * <li>Administration sends it; on arrival each line is marked as obtained or not (RSW 1.8.2) and
 * the obtained units enter the inventory.</li>
 * </ol>
 * Stock rows are locked while they change, so concurrent consumptions never go below zero.
 */
@Service
public class InventoryService {

    /** Far above any real purchase, and low enough for a sum of them to fit in the column. */
    static final int MAX_UNITS = 1_000_000;

    public record LineIn(@NotNull Long itemId, @Positive @Max(MAX_UNITS) int quantity) {}
    public record PriceIn(@NotNull Long lineId,
                          @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal unitPrice) {}

    private final InventoryRepositories.Items items;
    private final InventoryRepositories.Movements movements;
    private final InventoryRepositories.Suppliers suppliers;
    private final InventoryRepositories.Orders orders;
    private final ClinicalAccess access;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public InventoryService(InventoryRepositories.Items items, InventoryRepositories.Movements movements,
                            InventoryRepositories.Suppliers suppliers, InventoryRepositories.Orders orders,
                            ClinicalAccess access, NotificationService notifications, AuditService audit, Clock clock) {
        this.items = items;
        this.movements = movements;
        this.suppliers = suppliers;
        this.orders = orders;
        this.access = access;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    /** Which inventory a user can change: nursing staff the medication, kitchen staff the food. */
    public static void requireKind(AppUser user, Kind kind) {
        if (!user.can(kind == Kind.MEDICATION ? "inventory.medication" : "inventory.food")) {
            throw ApiException.forbidden(kind == Kind.MEDICATION ? "Solo enfermería maneja los medicamentos"
                    : "Solo cocina maneja los alimentos");
        }
    }

    /** CUS "Agregar nuevos medicamentos al inventario" (RSW 1.9.2). */
    @Transactional
    public Item addItem(AppUser user, Kind kind, String name, String unit, int quantity, int minQuantity,
                        LocalDate expiresOn, String details) {
        requireKind(user, kind);
        if (items.existsByKindAndNameIgnoreCase(kind, name.trim())) {
            throw ApiException.conflict("Ya existe \"" + name.trim() + "\" en el inventario");
        }
        Instant now = clock.instant();
        Item item = items.save(new Item(kind, name.trim(), unit, minQuantity, expiresOn, details, now));
        if (quantity > 0) {
            item.change(quantity, now);
            movements.save(new Movement(item.getId(), now, quantity, Movement.Reason.NEW_ITEM, null, user.getId(), null));
        }
        audit.record(user.getId(), "create", "inventory_item", item.getId(), Map.of("name", item.getName(),
                "quantity", quantity));
        return item;
    }

    /**
     * CUS "Decrementar inventario de medicamentos" / CUN "Brindar atención médica", step 4: the
     * nurse takes the medication given to a resident out of the inventory.
     */
    @Transactional
    public Item consume(AppUser user, Long itemId, int quantity, Long residentId, String notes) {
        Item item = items.lock(itemId).orElseThrow(() -> ApiException.notFound("Artículo"));
        requireKind(user, item.getKind());
        if (residentId != null) {
            access.require(user, residentId);
        }
        if (item.getQuantity() < quantity) {
            throw ApiException.conflict("No alcanza: hay " + item.getQuantity() + " " + item.getUnit() + " de "
                    + item.getName() + ". Avisá a la jefa para pedir más.");
        }
        Instant now = clock.instant();
        item.change(-quantity, now);
        movements.save(new Movement(item.getId(), now, -quantity, Movement.Reason.CONSUMPTION, residentId,
                user.getId(), notes));
        audit.record(user.getId(), "consume", "inventory_item", item.getId(), residentId == null
                ? Map.of("quantity", quantity) : Map.of("quantity", quantity, "resident_id", residentId));
        warnIfLow(item);
        return item;
    }

    /** Tells the head of the area, once a day for each item. */
    @Transactional
    public void warnIfLow(Item item) {
        if (item.low()) {
            notifications.toRolesOnce(List.of(item.getKind().head()), "low_stock", "Stock bajo: " + item.getName(),
                    "Quedan " + item.getQuantity() + " " + item.getUnit() + " (mínimo " + item.getMinQuantity() + ").",
                    "/inventario", "low_stock:" + item.getId() + ":" + LocalDate.now(clock));
        }
    }

    /** CUS "Solicitar pedido de medicamentos" (jefa de enfermería) and its food equivalent (jefe de cocina). */
    @Transactional
    public PurchaseOrder request(AppUser user, Kind kind, PurchaseOrder.Priority priority, String notes,
                                 List<LineIn> lines) {
        if (user.getRole() != kind.head()) {
            throw ApiException.forbidden(kind == Kind.MEDICATION ? "Los pedidos de medicamentos los hace la jefa de enfermería"
                    : "Los pedidos de alimentos los hace el jefe de cocina");
        }
        PurchaseOrder order = new PurchaseOrder(kind, priority, notes, user.getId(), clock.instant());
        for (LineIn line : lines) {
            Item item = items.findById(line.itemId()).orElseThrow(() -> ApiException.notFound("Artículo"));
            if (item.getKind() != kind) {
                throw ApiException.invalid(item.getName() + " no es del tipo del pedido");
            }
            order.addLine(item, line.quantity());
        }
        orders.save(order);
        notifications.toRoles(List.of(Role.ADMINISTRATIVE), "order_request",
                (priority == PurchaseOrder.Priority.URGENT ? "URGENTE: " : "") + "Pedido de "
                        + kind.label() + " #" + order.getId(),
                user.getFullName() + " pidió " + order.getLines().size() + " artículo(s).", "/pedidos");
        audit.record(user.getId(), "request", "purchase_order", order.getId(),
                Map.of("kind", kind, "priority", priority, "lines", order.getLines().size()));
        return order;
    }

    /** Administration completes supplier and prices ("Realizar pedido") and sends it for approval. */
    @Transactional
    public PurchaseOrder process(AppUser user, Long orderId, Long supplierId, List<PriceIn> prices) {
        PurchaseOrder order = orders.lock(orderId).orElseThrow(() -> ApiException.notFound("Pedido"));
        expect(order, Status.REQUESTED);
        Supplier supplier = suppliers.findById(supplierId).orElseThrow(() -> ApiException.notFound("Proveedor"));
        if (supplier.getKind() != order.getKind()) {
            throw ApiException.invalid("El proveedor no vende " + order.getKind().label());
        }
        order.setSupplier(supplier);
        for (PriceIn price : prices == null ? List.<PriceIn>of() : prices) {
            line(order, price.lineId()).setUnitPrice(price.unitPrice());
        }
        order.setStatus(Status.PENDING_APPROVAL);
        notifications.toRoles(List.of(Role.MANAGER), "order_approval", "Pedido #" + order.getId() + " para aprobar",
                supplier.getName() + ", total estimado " + money(order.total()), "/pedidos");
        audit.record(user.getId(), "process", "purchase_order", order.getId(),
                Map.of("supplier", supplier.getName(), "total", order.total()));
        return order;
    }

    @Transactional
    public PurchaseOrder decide(AppUser user, Long orderId, boolean approve, String note) {
        PurchaseOrder order = orders.lock(orderId).orElseThrow(() -> ApiException.notFound("Pedido"));
        expect(order, Status.PENDING_APPROVAL);
        order.decide(approve ? Status.APPROVED : Status.REJECTED, user.getId(), clock.instant(), note);
        String title = "Pedido #" + order.getId() + (approve ? " aprobado" : " rechazado");
        notifications.toUser(order.getRequestedBy(), "order_decision", title, note, "/pedidos");
        notifications.toRoles(List.of(Role.ADMINISTRATIVE), "order_decision", title, note, "/pedidos");
        audit.record(user.getId(), approve ? "approve" : "reject", "purchase_order", order.getId(),
                Map.of("note", note == null ? "" : note));
        return order;
    }

    @Transactional
    public PurchaseOrder send(AppUser user, Long orderId) {
        PurchaseOrder order = orders.lock(orderId).orElseThrow(() -> ApiException.notFound("Pedido"));
        expect(order, Status.APPROVED);
        order.setStatus(Status.SENT);
        audit.record(user.getId(), "send", "purchase_order", order.getId(), null);
        return order;
    }

    /** RSW 1.8.2: mark one line of the shopping list as obtained or not obtained. */
    @Transactional
    public PurchaseOrder markLine(AppUser user, Long orderId, Long lineId, Boolean obtained) {
        PurchaseOrder order = arrived(user, orderId);
        line(order, lineId).setObtained(obtained);
        return order;
    }

    /** Closes the order: the obtained lines enter the inventory. */
    @Transactional
    public PurchaseOrder receive(AppUser user, Long orderId) {
        PurchaseOrder order = arrived(user, orderId);
        if (order.getLines().stream().anyMatch(l -> l.getObtained() == null)) {
            throw ApiException.invalid("Marcá cada artículo como obtenido o no obtenido antes de cerrar el pedido");
        }
        Instant now = clock.instant();
        int units = 0;
        // Always in the same order, so two orders with the same items do not wait for each other.
        List<OrderLine> lines = order.getLines().stream()
                .sorted(Comparator.comparing(l -> l.getItem().getId())).toList();
        for (OrderLine line : lines) {
            if (Boolean.TRUE.equals(line.getObtained())) {
                Item item = items.lock(line.getItem().getId()).orElseThrow();
                item.change(line.getQuantity(), now);
                movements.save(new Movement(item.getId(), now, line.getQuantity(), Movement.Reason.RECEIVED, null,
                        user.getId(), "Pedido #" + order.getId()));
                units += line.getQuantity();
            }
        }
        order.setStatus(Status.RECEIVED);
        order.setReceivedAt(now);
        long missing = order.getLines().stream().filter(l -> Boolean.FALSE.equals(l.getObtained())).count();
        notifications.toUser(order.getRequestedBy(), "order_received", "Llegó el pedido #" + order.getId(),
                units + " unidades ingresaron al inventario"
                        + (missing > 0 ? "; " + missing + " artículo(s) no se consiguieron." : "."), "/pedidos");
        audit.record(user.getId(), "receive", "purchase_order", order.getId(), Map.of("units", units, "missing", missing));
        return order;
    }

    /** An order that is on its way: administration receives them all and each head only the ones of their area. */
    private PurchaseOrder arrived(AppUser user, Long orderId) {
        PurchaseOrder order = orders.lock(orderId).orElseThrow(() -> ApiException.notFound("Pedido"));
        if (!user.can("orders.process")) {
            requireKind(user, order.getKind());
        }
        expect(order, Status.SENT);
        return order;
    }

    private static OrderLine line(PurchaseOrder order, Long lineId) {
        return order.getLines().stream().filter(l -> l.getId().equals(lineId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Línea del pedido"));
    }

    private static String money(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.of("es", "AR")).format(amount);
    }

    private static void expect(PurchaseOrder order, Status status) {
        if (order.getStatus() != status) {
            throw ApiException.conflict("El pedido #" + order.getId() + " no está en el paso correcto (estado: "
                    + order.getStatus().label() + ")");
        }
    }
}
