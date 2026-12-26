package ar.edu.utn.frre.vitales.residents;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;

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
import jakarta.persistence.Table;

/** Class "RESIDENTE" of the domain model (nombre, apellido, DNI, tel, dirección, habitación, ingreso). */
@Entity
@Table(name = "resident")
public class Resident {

    public enum Status { PENDING_REVIEW, ACTIVE, DISCHARGED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "first_name")
    private String firstName;
    @Column(name = "last_name")
    private String lastName;
    private String dni;
    @Column(name = "birth_date")
    private LocalDate birthDate;
    private String phone;
    private String address;
    @Column(name = "emergency_contact")
    private String emergencyContact;
    @Column(name = "emergency_phone")
    private String emergencyPhone;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    private Room room;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "physician_id")
    private Physician physician;
    @Column(name = "admitted_on")
    private LocalDate admittedOn;
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING_REVIEW;
    @Column(name = "monthly_fee")
    private BigDecimal monthlyFee;
    @Column(name = "confirmed_by")
    private Long confirmedBy;
    @Column(name = "confirmed_at")
    private Instant confirmedAt;
    @Column(name = "discharged_on")
    private LocalDate dischargedOn;
    @Column(name = "discharge_reason")
    private String dischargeReason;

    protected Resident() {
    }

    public Resident(String firstName, String lastName, String dni, LocalDate birthDate, String emergencyContact,
                    String emergencyPhone, Room room, Physician physician, LocalDate admittedOn, BigDecimal monthlyFee) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.dni = dni;
        this.birthDate = birthDate;
        this.emergencyContact = emergencyContact;
        this.emergencyPhone = emergencyPhone;
        this.room = room;
        this.physician = physician;
        this.admittedOn = admittedOn;
        this.monthlyFee = monthlyFee;
    }

    public String fullName() {
        return firstName + " " + lastName;
    }

    /** As the lists show it: "Fernández, Rosa". */
    public String listName() {
        return lastName + ", " + firstName;
    }

    public String roomNumber() {
        return room == null ? "-" : room.getNumber();
    }

    public String physicianName() {
        return physician == null ? null : physician.getFullName();
    }

    public void confirm(Long userId, Instant at) {
        this.confirmedBy = userId;
        this.confirmedAt = at;
        this.status = Status.ACTIVE;
    }

    public void discharge(LocalDate on, String reason) {
        this.dischargedOn = on;
        this.dischargeReason = reason;
        this.status = Status.DISCHARGED;
    }

    public int ageOn(LocalDate day) {
        return Period.between(birthDate, day).getYears();
    }

    public Long getId() { return id; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String v) { this.firstName = v; }
    public String getLastName() { return lastName; }
    public void setLastName(String v) { this.lastName = v; }
    public String getDni() { return dni; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate v) { this.birthDate = v; }
    public String getPhone() { return phone; }
    public void setPhone(String v) { this.phone = v; }
    public String getAddress() { return address; }
    public void setAddress(String v) { this.address = v; }
    public String getEmergencyContact() { return emergencyContact; }
    public void setEmergencyContact(String v) { this.emergencyContact = v; }
    public String getEmergencyPhone() { return emergencyPhone; }
    public void setEmergencyPhone(String v) { this.emergencyPhone = v; }
    public Room getRoom() { return room; }
    public void setRoom(Room room) { this.room = room; }
    public Physician getPhysician() { return physician; }
    public void setPhysician(Physician physician) { this.physician = physician; }
    public LocalDate getAdmittedOn() { return admittedOn; }
    public Status getStatus() { return status; }
    public BigDecimal getMonthlyFee() { return monthlyFee; }
    public void setMonthlyFee(BigDecimal v) { this.monthlyFee = v; }
    public Long getConfirmedBy() { return confirmedBy; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public LocalDate getDischargedOn() { return dischargedOn; }
    public String getDischargeReason() { return dischargeReason; }
}
