package ar.edu.utn.frre.vitales.security;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Roles of the staff (ERS 2.3 "Características de los usuarios") and what each can do
 * (RSW 1.6.4, RNF 1.6). The permissions follow the system use case diagram (TPI 2, version 2).
 */
public enum Role {
    MANAGER("Gerente", Area.MANAGEMENT),
    HEAD_NURSE("Jefa de enfermería", Area.NURSING),
    NURSE("Enfermero/a", Area.NURSING),
    HEAD_COOK("Jefe de cocina", Area.KITCHEN),
    COOK("Cocinero/a", Area.KITCHEN),
    RECEPTIONIST("Recepcionista", Area.RECEPTION),
    ADMINISTRATIVE("Administración", Area.ADMINISTRATION);

    public enum Area { MANAGEMENT, NURSING, KITCHEN, RECEPTION, ADMINISTRATION }

    private final String label;
    private final Area area;

    Role(String label, Area area) {
        this.label = label;
        this.area = area;
    }

    public String label() { return label; }
    public Area area() { return area; }

    private static final Set<Role> ALL = Set.of(values());

    /** Permission → roles that have it. */
    private static final java.util.Map<String, Set<Role>> MATRIX = java.util.Map.ofEntries(
            // RU1: residents
            java.util.Map.entry("residents.read", Set.of(MANAGER, HEAD_NURSE, NURSE, RECEPTIONIST, ADMINISTRATIVE)),
            java.util.Map.entry("residents.write", Set.of(MANAGER, HEAD_NURSE, NURSE, RECEPTIONIST, ADMINISTRATIVE)),
            java.util.Map.entry("residents.confirm", Set.of(MANAGER)),
            java.util.Map.entry("nurses.assign", Set.of(MANAGER, HEAD_NURSE)),
            // RU2 / RU5: medical record
            java.util.Map.entry("records.read", Set.of(MANAGER, HEAD_NURSE, NURSE)),
            java.util.Map.entry("records.edit", Set.of(MANAGER, HEAD_NURSE, NURSE)),
            java.util.Map.entry("records.approve", Set.of(MANAGER, HEAD_NURSE)),
            // RU3 / RU4: diets and menus
            java.util.Map.entry("diets.manage", Set.of(MANAGER, HEAD_NURSE)),
            java.util.Map.entry("kitchen.read", Set.of(MANAGER, HEAD_NURSE, NURSE, HEAD_COOK, COOK)),
            java.util.Map.entry("menus.write", Set.of(HEAD_NURSE, HEAD_COOK, COOK)),
            // RU8 / RU10: inventory and orders
            java.util.Map.entry("inventory.read", Set.of(MANAGER, HEAD_NURSE, NURSE, HEAD_COOK, COOK, ADMINISTRATIVE)),
            java.util.Map.entry("inventory.medication", Set.of(HEAD_NURSE, NURSE)),
            java.util.Map.entry("inventory.food", Set.of(HEAD_COOK, COOK)),
            java.util.Map.entry("orders.read", Set.of(MANAGER, HEAD_NURSE, HEAD_COOK, ADMINISTRATIVE)),
            java.util.Map.entry("orders.request", Set.of(HEAD_NURSE, HEAD_COOK)),
            java.util.Map.entry("orders.process", Set.of(ADMINISTRATIVE)),
            java.util.Map.entry("orders.approve", Set.of(MANAGER)),
            java.util.Map.entry("suppliers.manage", Set.of(ADMINISTRATIVE)),
            // Agenda
            java.util.Map.entry("appointments.read", Set.of(MANAGER, HEAD_NURSE, NURSE, RECEPTIONIST)),
            java.util.Map.entry("appointments.write", Set.of(MANAGER, HEAD_NURSE, RECEPTIONIST)),
            java.util.Map.entry("activities.read", ALL),
            java.util.Map.entry("activities.write", Set.of(ADMINISTRATIVE)),
            java.util.Map.entry("activities.enroll", Set.of(RECEPTIONIST, ADMINISTRATIVE)),
            // Fees and finances
            java.util.Map.entry("billing.read", Set.of(MANAGER, RECEPTIONIST, ADMINISTRATIVE)),
            java.util.Map.entry("billing.charge", Set.of(RECEPTIONIST, ADMINISTRATIVE)),
            java.util.Map.entry("finance.read", Set.of(MANAGER)),
            // RU6: reports, users, audit
            java.util.Map.entry("reports.read", Set.of(MANAGER, ADMINISTRATIVE)),
            java.util.Map.entry("users.manage", Set.of(MANAGER, ADMINISTRATIVE)),
            java.util.Map.entry("audit.read", Set.of(MANAGER, ADMINISTRATIVE)),
            // RU7: internal chat
            java.util.Map.entry("chat", ALL));

    public boolean can(String permission) {
        Set<Role> roles = MATRIX.get(permission);
        if (roles == null) {
            throw new IllegalArgumentException("Unknown permission " + permission);
        }
        return roles.contains(this);
    }

    public List<String> permissions() {
        return MATRIX.entrySet().stream().filter(e -> e.getValue().contains(this)).map(java.util.Map.Entry::getKey)
                .sorted().toList();
    }

    /** Chat channels this role takes part in (RSW 1.7.3: group chats by area). */
    public List<String> chatChannels() {
        return switch (area) {
            case NURSING -> List.of("GENERAL", "NURSING");
            case KITCHEN -> List.of("GENERAL", "KITCHEN");
            case RECEPTION, ADMINISTRATION -> List.of("GENERAL", "ADMINISTRATION");
            case MANAGEMENT -> List.of("GENERAL", "NURSING", "KITCHEN", "ADMINISTRATION");
        };
    }

    public static List<String> allPermissions() {
        return Arrays.stream(values()).flatMap(r -> r.permissions().stream()).distinct().sorted().toList();
    }
}
