package ar.edu.utn.frre.vitales.inventory;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import ar.edu.utn.frre.vitales.security.Role;

/**
 * Inventories, suppliers and orders. The domain model had separate classes for medication and
 * food (inventory, order, order line, supplier); here they share tables with a {@link Kind}.
 */
public final class InventoryEntities {

    private InventoryEntities() {
    }

    /** What is stored, how it is called and who is in charge of it. */
    public enum Kind {
        MEDICATION("medicamentos", Role.HEAD_NURSE), FOOD("alimentos", Role.HEAD_COOK);

        private final String label;
        private final Role head;

        Kind(String label, Role head) {
            this.label = label;
            this.head = head;
        }

        public String label() { return label; }
        public Role head() { return head; }
    }

    @Entity(name = "Supplier")
    @Table(name = "supplier")
    public static class Supplier {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        private String name;
        @Enumerated(EnumType.STRING)
        private Kind kind;
        private String phone;
        private String email;
        private String address;

        protected Supplier() {
        }

        public Supplier(String name, Kind kind, String phone, String email, String address) {
            this.name = name;
            this.kind = kind;
            this.phone = phone;
            this.email = email;
            this.address = address;
        }

        public Long getId() { return id; }
        public String getName() { return name; }
        public Kind getKind() { return kind; }
        public String getPhone() { return phone; }
        public String getEmail() { return email; }
        public String getAddress() { return address; }
    }

    @Entity(name = "Item")
    @Table(name = "inventory_item")
    public static class Item {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Enumerated(EnumType.STRING)
        private Kind kind;
        private String name;
        private String unit;
        private int quantity;
        @Column(name = "min_quantity")
        private int minQuantity;
        @Column(name = "expires_on")
        private LocalDate expiresOn;
        private String details;
        @Column(name = "updated_at")
        private Instant updatedAt;

        protected Item() {
        }

        public Item(Kind kind, String name, String unit, int minQuantity, LocalDate expiresOn, String details,
                    Instant at) {
            this.kind = kind;
            this.name = name;
            this.unit = unit;
            this.minQuantity = minQuantity;
            this.expiresOn = expiresOn;
            this.details = details;
            this.updatedAt = at;
        }

        public Long getId() { return id; }
        public Kind getKind() { return kind; }
        public String getName() { return name; }
        public String getUnit() { return unit; }
        public int getQuantity() { return quantity; }
        public int getMinQuantity() { return minQuantity; }
        public LocalDate getExpiresOn() { return expiresOn; }
        public String getDetails() { return details; }

        public void change(int delta, Instant at) {
            if (quantity + delta < 0) {
                throw new IllegalStateException("negative stock");
            }
            this.quantity += delta;
            this.updatedAt = at;
        }

        public boolean low() {
            return quantity <= minQuantity;
        }

        /** There is some left and it expires within thirty days, or already did. */
        public boolean expiring(LocalDate today) {
            return expiresOn != null && quantity > 0 && !expiresOn.isAfter(today.plusDays(30));
        }
    }

    @Entity(name = "Movement")
    @Table(name = "inventory_movement")
    public static class Movement {
        public enum Reason { CONSUMPTION, RECEIVED, ADJUSTMENT, NEW_ITEM }

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "item_id")
        private Long itemId;
        private Instant at;
        private int quantity;
        @Enumerated(EnumType.STRING)
        private Reason reason;
        @Column(name = "resident_id")
        private Long residentId;
        @Column(name = "user_id")
        private Long userId;
        private String notes;

        protected Movement() {
        }

        public Movement(Long itemId, Instant at, int quantity, Reason reason, Long residentId, Long userId, String notes) {
            this.itemId = itemId;
            this.at = at;
            this.quantity = quantity;
            this.reason = reason;
            this.residentId = residentId;
            this.userId = userId;
            this.notes = notes;
        }

        public Long getId() { return id; }
        public Long getItemId() { return itemId; }
        public Instant getAt() { return at; }
        public int getQuantity() { return quantity; }
        public Reason getReason() { return reason; }
        public Long getResidentId() { return residentId; }
        public Long getUserId() { return userId; }
        public String getNotes() { return notes; }
    }

    @Entity(name = "PurchaseOrder")
    @Table(name = "purchase_order")
    public static class PurchaseOrder {
        public enum Priority { LOW, URGENT }
        public enum Status {
            REQUESTED("pedido"), PENDING_APPROVAL("para aprobar"), APPROVED("aprobado"), REJECTED("rechazado"),
            SENT("enviado al proveedor"), RECEIVED("recibido");

            private final String label;

            Status(String label) {
                this.label = label;
            }

            public String label() { return label; }
        }

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Enumerated(EnumType.STRING)
        private Kind kind;
        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "supplier_id")
        private Supplier supplier;
        @Enumerated(EnumType.STRING)
        private Priority priority;
        @Enumerated(EnumType.STRING)
        private Status status = Status.REQUESTED;
        private String notes;
        @Column(name = "requested_by")
        private Long requestedBy;
        @Column(name = "requested_at")
        private Instant requestedAt;
        @Column(name = "decided_by")
        private Long decidedBy;
        @Column(name = "decided_at")
        private Instant decidedAt;
        @Column(name = "decision_note")
        private String decisionNote;
        @Column(name = "received_at")
        private Instant receivedAt;
        @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
        @OrderBy("id")
        private List<OrderLine> lines = new ArrayList<>();

        protected PurchaseOrder() {
        }

        public PurchaseOrder(Kind kind, Priority priority, String notes, Long requestedBy, Instant at) {
            this.kind = kind;
            this.priority = priority;
            this.notes = notes;
            this.requestedBy = requestedBy;
            this.requestedAt = at;
        }

        public void addLine(Item item, int quantity) {
            lines.add(new OrderLine(this, item, quantity));
        }

        public Long getId() { return id; }
        public Kind getKind() { return kind; }
        public Supplier getSupplier() { return supplier; }
        public void setSupplier(Supplier supplier) { this.supplier = supplier; }
        public Priority getPriority() { return priority; }
        public Status getStatus() { return status; }
        public void setStatus(Status status) { this.status = status; }
        public String getNotes() { return notes; }
        public Long getRequestedBy() { return requestedBy; }
        public Instant getRequestedAt() { return requestedAt; }
        public Long getDecidedBy() { return decidedBy; }
        public Instant getDecidedAt() { return decidedAt; }
        public String getDecisionNote() { return decisionNote; }
        public Instant getReceivedAt() { return receivedAt; }
        public void setReceivedAt(Instant at) { this.receivedAt = at; }
        public List<OrderLine> getLines() { return lines; }

        public void decide(Status status, Long userId, Instant at, String note) {
            this.status = status;
            this.decidedBy = userId;
            this.decidedAt = at;
            this.decisionNote = note;
        }

        public BigDecimal total() {
            return lines.stream().filter(l -> l.getUnitPrice() != null)
                    .map(l -> l.getUnitPrice().multiply(BigDecimal.valueOf(l.getQuantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    @Entity(name = "OrderLine")
    @Table(name = "purchase_order_line")
    public static class OrderLine {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "order_id")
        private PurchaseOrder order;
        @ManyToOne(fetch = FetchType.LAZY)
        @JoinColumn(name = "item_id")
        private Item item;
        private int quantity;
        @Column(name = "unit_price")
        private BigDecimal unitPrice;
        private Boolean obtained;

        protected OrderLine() {
        }

        OrderLine(PurchaseOrder order, Item item, int quantity) {
            this.order = order;
            this.item = item;
            this.quantity = quantity;
        }

        public Long getId() { return id; }
        public Item getItem() { return item; }
        public int getQuantity() { return quantity; }
        public BigDecimal getUnitPrice() { return unitPrice; }
        public void setUnitPrice(BigDecimal v) { this.unitPrice = v; }
        public Boolean getObtained() { return obtained; }
        public void setObtained(Boolean v) { this.obtained = v; }
    }
}
