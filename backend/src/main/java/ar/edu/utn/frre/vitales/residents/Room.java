package ar.edu.utn.frre.vitales.residents;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A room of the residence. The class model had only "Num. habitación"; beds allow shared rooms. */
@Entity
@Table(name = "room")
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String number;
    private int floor;
    private int beds;

    protected Room() {
    }

    public Room(String number, int floor, int beds) {
        this.number = number;
        this.floor = floor;
        this.beds = beds;
    }

    public Long getId() { return id; }
    public String getNumber() { return number; }
    public int getFloor() { return floor; }
    public int getBeds() { return beds; }
}
