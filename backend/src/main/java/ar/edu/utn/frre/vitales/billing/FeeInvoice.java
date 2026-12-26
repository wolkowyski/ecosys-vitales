package ar.edu.utn.frre.vitales.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Class "FACTURA DE CUOTA" of the domain model (monto total, fecha de pago, estado de cuota). */
@Entity
@Table(name = "fee_invoice")
public class FeeInvoice {

    public enum Status { PENDING, PAID }

    public enum Method { CASH, TRANSFER, DEBIT, CREDIT }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "resident_id")
    private Long residentId;
    /** First day of the month. */
    private LocalDate period;
    private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;
    @Column(name = "paid_at")
    private Instant paidAt;
    @Enumerated(EnumType.STRING)
    private Method method;
    @Column(name = "received_by")
    private Long receivedBy;

    protected FeeInvoice() {
    }

    public FeeInvoice(Long residentId, LocalDate period, BigDecimal amount) {
        this.residentId = residentId;
        this.period = period;
        this.amount = amount;
    }

    public Long getId() { return id; }
    public Long getResidentId() { return residentId; }
    public LocalDate getPeriod() { return period; }
    public BigDecimal getAmount() { return amount; }
    public Status getStatus() { return status; }
    public Instant getPaidAt() { return paidAt; }
    public Method getMethod() { return method; }
    public Long getReceivedBy() { return receivedBy; }

    public void pay(Method method, Long userId, Instant at) {
        this.status = Status.PAID;
        this.method = method;
        this.receivedBy = userId;
        this.paidAt = at;
    }
}
