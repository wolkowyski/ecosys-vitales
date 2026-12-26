package ar.edu.utn.frre.vitales.inventory;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Kind;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Movement;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Supplier;
import ar.edu.utn.frre.vitales.inventory.InventoryService.LineIn;
import ar.edu.utn.frre.vitales.inventory.InventoryService.PriceIn;
import ar.edu.utn.frre.vitales.residents.ClinicalAccess;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.UserNames;

@RestController
@RequestMapping("/api")
public class InventoryController {

    public record ItemOut(Long id, String kind, String name, String unit, int quantity, int minQuantity,
                          LocalDate expiresOn, String details, boolean low, boolean expiring) {}
    public record ItemIn(@NotNull Kind kind, @NotBlank @Size(max = 120) String name,
                         @NotBlank @Size(max = 30) String unit,
                         @Min(0) @Max(InventoryService.MAX_UNITS) int quantity,
                         @Min(0) @Max(InventoryService.MAX_UNITS) int minQuantity, LocalDate expiresOn,
                         @Size(max = 200) String details) {}
    public record Consume(@Positive int quantity, Long residentId, @Size(max = 200) String notes) {}
    public record MovementOut(Long id, Instant at, String item, int quantity, String reason, String resident,
                              String user, String notes) {}
    public record OrderIn(@NotNull Kind kind, @NotNull PurchaseOrder.Priority priority,
                          @Size(max = 300) String notes, @NotEmpty List<@Valid LineIn> lines) {}
    public record Process(@NotNull Long supplierId, List<@Valid PriceIn> prices) {}
    public record Decision(@Size(max = 300) String note) {}
    public record Mark(Boolean obtained) {}
    public record LineOut(Long id, Long itemId, String item, String unit, int quantity, BigDecimal unitPrice,
                          Boolean obtained, int stock) {}
    public record OrderOut(Long id, String kind, String priority, String status, String supplier, String notes,
                           String requestedBy, Instant requestedAt, String decidedBy, Instant decidedAt,
                           String decisionNote, Instant receivedAt, BigDecimal total, List<LineOut> lines) {}
    public record SupplierIn(@NotBlank @Size(max = 120) String name, @NotNull Kind kind, @Size(max = 30) String phone,
                             @Email @Size(max = 120) String email, @Size(max = 160) String address) {}

    private static final String RESERVED = "(reservado)";

    private final InventoryService service;
    private final InventoryRepositories.Items items;
    private final InventoryRepositories.Movements movements;
    private final InventoryRepositories.Suppliers suppliers;
    private final InventoryRepositories.Orders orders;
    private final ResidentRepositories.Residents residents;
    private final ClinicalAccess access;
    private final CurrentUser current;
    private final UserNames names;
    private final AuditService audit;
    private final Clock clock;

    public InventoryController(InventoryService service, InventoryRepositories.Items items,
                               InventoryRepositories.Movements movements, InventoryRepositories.Suppliers suppliers,
                               InventoryRepositories.Orders orders, ResidentRepositories.Residents residents,
                               ClinicalAccess access, CurrentUser current, UserNames names, AuditService audit, Clock clock) {
        this.service = service;
        this.items = items;
        this.movements = movements;
        this.suppliers = suppliers;
        this.orders = orders;
        this.residents = residents;
        this.access = access;
        this.current = current;
        this.names = names;
        this.audit = audit;
        this.clock = clock;
    }

    /** CUS "Consultar inventario de medicamentos" (and of food). */
    @GetMapping("/inventory")
    @PreAuthorize("hasAuthority('inventory.read')")
    public List<ItemOut> inventory(@RequestParam(required = false) Kind kind) {
        List<Item> found = kind == null ? items.findAllByOrderByKindAscNameAsc() : items.findByKindOrderByNameAsc(kind);
        return found.stream().map(this::itemOut).toList();
    }

    @PostMapping("/inventory")
    @PreAuthorize("hasAuthority('inventory.medication') or hasAuthority('inventory.food')")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemOut addItem(@Valid @RequestBody ItemIn b) {
        return itemOut(service.addItem(current.get(), b.kind(), b.name(), b.unit(), b.quantity(), b.minQuantity(),
                b.expiresOn(), b.details()));
    }

    @PostMapping("/inventory/{id}/consume")
    @PreAuthorize("hasAuthority('inventory.medication') or hasAuthority('inventory.food')")
    public ItemOut consume(@PathVariable Long id, @Valid @RequestBody Consume b) {
        return itemOut(service.consume(current.get(), id, b.quantity(), b.residentId(), b.notes()));
    }

    /** Who received each medicine is clinical data: only whoever can open the file of that resident reads the name. */
    @GetMapping("/inventory/movements")
    @PreAuthorize("hasAuthority('inventory.read')")
    @Transactional(readOnly = true)
    public List<MovementOut> movements(@RequestParam(required = false) Long itemId) {
        AppUser user = current.get();
        List<Movement> found = itemId == null ? movements.findTop200ByOrderByAtDesc()
                : movements.findTop100ByItemIdOrderByAtDesc(itemId);
        Map<Long, String> itemNames = items.findAll().stream().collect(Collectors.toMap(Item::getId, Item::getName));
        Map<Long, String> residentNames = residents.findAll().stream()
                .collect(Collectors.toMap(Resident::getId, Resident::fullName));
        Map<Long, String> userNames = names.all();
        Set<Long> mine = access.restrictedToAssigned(user) ? access.assignedTo(user) : null;
        return found.stream().map(m -> {
            Long residentId = m.getResidentId();
            boolean visible = user.can("records.read") && (mine == null || mine.contains(residentId));
            String resident = residentId == null || visible ? residentNames.get(residentId) : RESERVED;
            return new MovementOut(m.getId(), m.getAt(), itemNames.get(m.getItemId()), m.getQuantity(),
                    m.getReason().name(), resident, userNames.get(m.getUserId()), m.getNotes());
        }).toList();
    }

    // ---- orders --------------------------------------------------------------------------------

    @GetMapping("/orders")
    @PreAuthorize("hasAuthority('orders.read')")
    @Transactional(readOnly = true)
    public List<OrderOut> orders(@RequestParam(defaultValue = "open") String filter,
                                 @RequestParam(defaultValue = "50") int limit) {
        List<PurchaseOrder.Status> statuses = switch (filter) {
            case "all" -> List.of(PurchaseOrder.Status.values());
            case "closed" -> List.of(PurchaseOrder.Status.RECEIVED, PurchaseOrder.Status.REJECTED);
            default -> List.of(PurchaseOrder.Status.REQUESTED, PurchaseOrder.Status.PENDING_APPROVAL,
                    PurchaseOrder.Status.APPROVED, PurchaseOrder.Status.SENT);
        };
        Map<Long, String> userNames = names.all();
        return orders.findByStatusInOrderByRequestedAtDesc(statuses, PageRequest.of(0, Math.max(limit, 1))).stream()
                .map(o -> orderOut(o, userNames)).toList();
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAuthority('orders.request')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public OrderOut request(@Valid @RequestBody OrderIn b) {
        return orderOut(service.request(current.get(), b.kind(), b.priority(), b.notes(), b.lines()), names.all());
    }

    @PostMapping("/orders/{id}/process")
    @PreAuthorize("hasAuthority('orders.process')")
    @Transactional
    public OrderOut process(@PathVariable Long id, @Valid @RequestBody Process b) {
        return orderOut(service.process(current.get(), id, b.supplierId(), b.prices()), names.all());
    }

    /** CUS "Aprobar/Rechazar pedido a proveedor" (gerente). */
    @PostMapping("/orders/{id}/approve")
    @PreAuthorize("hasAuthority('orders.approve')")
    @Transactional
    public OrderOut approve(@PathVariable Long id, @Valid @RequestBody(required = false) Decision b) {
        return orderOut(service.decide(current.get(), id, true, b == null ? null : b.note()), names.all());
    }

    @PostMapping("/orders/{id}/reject")
    @PreAuthorize("hasAuthority('orders.approve')")
    @Transactional
    public OrderOut reject(@PathVariable Long id, @Valid @RequestBody(required = false) Decision b) {
        return orderOut(service.decide(current.get(), id, false, b == null ? null : b.note()), names.all());
    }

    @PostMapping("/orders/{id}/send")
    @PreAuthorize("hasAuthority('orders.process')")
    @Transactional
    public OrderOut send(@PathVariable Long id) {
        return orderOut(service.send(current.get(), id), names.all());
    }

    @PatchMapping("/orders/{id}/lines/{lineId}")
    @PreAuthorize("hasAuthority('orders.process') or hasAuthority('orders.request')")
    @Transactional
    public OrderOut mark(@PathVariable Long id, @PathVariable Long lineId, @RequestBody Mark b) {
        return orderOut(service.markLine(current.get(), id, lineId, b.obtained()), names.all());
    }

    @PostMapping("/orders/{id}/receive")
    @PreAuthorize("hasAuthority('orders.process') or hasAuthority('orders.request')")
    @Transactional
    public OrderOut receive(@PathVariable Long id) {
        return orderOut(service.receive(current.get(), id), names.all());
    }

    // ---- suppliers (CUS "Consultar proveedores") ------------------------------------------------

    @GetMapping("/suppliers")
    @PreAuthorize("hasAuthority('orders.read')")
    public List<Supplier> suppliers() {
        return suppliers.findAllByOrderByKindAscNameAsc();
    }

    @PostMapping("/suppliers")
    @PreAuthorize("hasAuthority('suppliers.manage')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Supplier addSupplier(@Valid @RequestBody SupplierIn b) {
        Supplier s = suppliers.save(new Supplier(b.name(), b.kind(), b.phone(), b.email(), b.address()));
        audit.record(current.id(), "create", "supplier", s.getId(), Map.of("name", s.getName()));
        return s;
    }

    private ItemOut itemOut(Item i) {
        return new ItemOut(i.getId(), i.getKind().name(), i.getName(), i.getUnit(), i.getQuantity(), i.getMinQuantity(),
                i.getExpiresOn(), i.getDetails(), i.low(), i.expiring(LocalDate.now(clock)));
    }

    private OrderOut orderOut(PurchaseOrder o, Map<Long, String> userNames) {
        List<LineOut> lines = o.getLines().stream().map(l -> new LineOut(l.getId(), l.getItem().getId(),
                l.getItem().getName(), l.getItem().getUnit(), l.getQuantity(), l.getUnitPrice(), l.getObtained(),
                l.getItem().getQuantity())).toList();
        return new OrderOut(o.getId(), o.getKind().name(), o.getPriority().name(), o.getStatus().name(),
                o.getSupplier() == null ? null : o.getSupplier().getName(), o.getNotes(), userNames.get(o.getRequestedBy()),
                o.getRequestedAt(), userNames.get(o.getDecidedBy()), o.getDecidedAt(), o.getDecisionNote(),
                o.getReceivedAt(), o.total(), lines);
    }
}
