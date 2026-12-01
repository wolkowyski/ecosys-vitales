package ar.edu.utn.frre.vitales.residents;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Médico de cabecera (class "MÉDICO DE CABECERA": nombre, num. tel, especialidad). */
@Entity
@Table(name = "physician")
public class Physician {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "full_name")
    private String fullName;
    private String specialty;
    private String phone;

    protected Physician() {
    }

    public Physician(String fullName, String specialty, String phone) {
        this.fullName = fullName;
        this.specialty = specialty;
        this.phone = phone;
    }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public String getSpecialty() { return specialty; }
    public String getPhone() { return phone; }
}
