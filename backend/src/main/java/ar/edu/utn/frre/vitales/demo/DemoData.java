package ar.edu.utn.frre.vitales.demo;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frre.vitales.agenda.AgendaController;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Activity;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Appointment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Enrollment;
import ar.edu.utn.frre.vitales.billing.BillingController;
import ar.edu.utn.frre.vitales.billing.BillingController.FeeInvoice;
import ar.edu.utn.frre.vitales.chat.ChatController;
import ar.edu.utn.frre.vitales.common.AppProperties;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Item;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Kind;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Movement;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.PurchaseOrder;
import ar.edu.utn.frre.vitales.inventory.InventoryEntities.Supplier;
import ar.edu.utn.frre.vitales.inventory.InventoryRepositories;
import ar.edu.utn.frre.vitales.medical.ClinicalData;
import ar.edu.utn.frre.vitales.medical.ClinicalData.Medication;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.CareNote;
import ar.edu.utn.frre.vitales.medical.MedicalEntities.MedicalRecord;
import ar.edu.utn.frre.vitales.medical.MedicalRecordService;
import ar.edu.utn.frre.vitales.medical.MedicalRepositories;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.Menu;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.ResidentDiet;
import ar.edu.utn.frre.vitales.nutrition.NutritionRepositories;
import ar.edu.utn.frre.vitales.residents.NurseAssignment;
import ar.edu.utn.frre.vitales.residents.Physician;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.residents.Room;
import ar.edu.utn.frre.vitales.residents.WaitlistEntry;
import ar.edu.utn.frre.vitales.security.Role;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.AppUserRepository;

/**
 * Demo data for the fictional scenario of the cátedra (Vitales S.A., Resistencia). Every person
 * is invented. Generated relative to today and with a fixed random seed. Runs only when the
 * database has no users and {@code vitales.demo=true}.
 */
@Component
@Order(1)
public class DemoData implements ApplicationRunner {

    public static final String PASSWORD = "vitales";
    private static final Logger log = LoggerFactory.getLogger(DemoData.class);

    private final AppProperties properties;
    private final TransactionTemplate tx;
    private final AppUserRepository users;
    private final PasswordEncoder passwords;
    private final ResidentRepositories.Rooms rooms;
    private final ResidentRepositories.Physicians physicians;
    private final ResidentRepositories.Residents residents;
    private final ResidentRepositories.Assignments assignments;
    private final ResidentRepositories.Waitlist waitlist;
    private final NutritionRepositories.Diets diets;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final NutritionRepositories.Menus menus;
    private final MedicalRecordService records;
    private final MedicalRepositories.Records recordRepo;
    private final MedicalRepositories.CareNotes careNotes;
    private final InventoryRepositories.Items items;
    private final InventoryRepositories.Movements movements;
    private final InventoryRepositories.Suppliers suppliers;
    private final InventoryRepositories.Orders orders;
    private final AgendaController.Appointments appointments;
    private final AgendaController.Activities activities;
    private final AgendaController.Enrollments enrollments;
    private final BillingController.Invoices invoices;
    private final ChatController.Messages chat;
    private final Clock clock;
    private final ZoneId zone;
    private final Random random = new Random(2024);

    public DemoData(AppProperties properties, TransactionTemplate tx, AppUserRepository users, PasswordEncoder passwords,
                    ResidentRepositories.Rooms rooms, ResidentRepositories.Physicians physicians,
                    ResidentRepositories.Residents residents, ResidentRepositories.Assignments assignments,
                    ResidentRepositories.Waitlist waitlist, NutritionRepositories.Diets diets,
                    NutritionRepositories.ResidentDiets residentDiets, NutritionRepositories.Menus menus,
                    MedicalRecordService records, MedicalRepositories.Records recordRepo,
                    MedicalRepositories.CareNotes careNotes, InventoryRepositories.Items items,
                    InventoryRepositories.Movements movements, InventoryRepositories.Suppliers suppliers,
                    InventoryRepositories.Orders orders, AgendaController.Appointments appointments,
                    AgendaController.Activities activities, AgendaController.Enrollments enrollments,
                    BillingController.Invoices invoices, ChatController.Messages chat, Clock clock) {
        this.properties = properties;
        this.tx = tx;
        this.users = users;
        this.passwords = passwords;
        this.rooms = rooms;
        this.physicians = physicians;
        this.residents = residents;
        this.assignments = assignments;
        this.waitlist = waitlist;
        this.diets = diets;
        this.residentDiets = residentDiets;
        this.menus = menus;
        this.records = records;
        this.recordRepo = recordRepo;
        this.careNotes = careNotes;
        this.items = items;
        this.movements = movements;
        this.suppliers = suppliers;
        this.orders = orders;
        this.appointments = appointments;
        this.activities = activities;
        this.enrollments = enrollments;
        this.invoices = invoices;
        this.chat = chat;
        this.clock = clock;
        this.zone = ZoneId.of(properties.timeZone());
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.demo() || users.count() > 0) {
            return;
        }
        tx.executeWithoutResult(s -> load());
        log.info("Demo data loaded. Users: gerente, jefa, enfermero, cocina, cocinero, recepcion, administracion "
                + "(password \"{}\")", PASSWORD);
    }

    private Instant at(LocalDate day, int hour, int minute) {
        return day.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant();
    }

    private AppUser user(String username, String name, Role role) {
        return users.save(new AppUser(username, name, username + "@vitales.example", role, passwords.encode(PASSWORD)));
    }

    private void load() {
        LocalDate today = LocalDate.now(clock);

        // ---- staff --------------------------------------------------------------------------
        AppUser manager = user("gerente", "Dr. Luis Anchorena", Role.MANAGER);
        AppUser headNurse = user("jefa", "Lic. Marta Giménez", Role.HEAD_NURSE);
        AppUser nurse1 = user("enfermero", "Julián Ríos", Role.NURSE);
        AppUser nurse2 = user("enfermera", "Paola Benítez", Role.NURSE);
        AppUser nurse3 = user("enfermero3", "Diego Maidana", Role.NURSE);
        AppUser headCook = user("cocina", "Ramón Sosa", Role.HEAD_COOK);
        AppUser cook = user("cocinero", "Lucía Romero", Role.COOK);
        AppUser reception = user("recepcion", "Sofía Acosta", Role.RECEPTIONIST);
        AppUser admin = user("administracion", "Lic. Cecilia Pérez", Role.ADMINISTRATIVE);

        // ---- rooms and doctors ----------------------------------------------------------------
        List<Room> roomList = new ArrayList<>();
        int[][] layout = {{1, 1}, {1, 2}, {1, 2}, {1, 1}, {1, 2}, {2, 2}, {2, 1}, {2, 2}, {2, 1}, {2, 2}};
        for (int i = 0; i < layout.length; i++) {
            roomList.add(rooms.save(new Room(String.valueOf(layout[i][0] * 100 + i + 1), layout[i][0], layout[i][1])));
        }
        List<Physician> doctors = List.of(
                physicians.save(new Physician("Dra. Graciela Ojeda", "Clínica médica", "362 4410021")),
                physicians.save(new Physician("Dr. Hernán Vera", "Cardiología", "362 4410022")),
                physicians.save(new Physician("Dra. Silvia Duarte", "Geriatría", "362 4410023")),
                physicians.save(new Physician("Dr. Pablo Escobar Ríos", "Neurología", "362 4410024")));

        // ---- diets ----------------------------------------------------------------------------
        DietType normal = diets.save(new DietType("General", "Alimentación general equilibrada", null, 2000, false));
        DietType lowSalt = diets.save(new DietType("Hiposódica", "Para hipertensión e insuficiencia cardíaca",
                "Sin sal agregada; evitar embutidos y caldos", 1900, true));
        DietType diabetic = diets.save(new DietType("Diabética", "Hidratos controlados y repartidos",
                "Sin azúcar; harinas integrales; fruta con control", 1800, true));
        DietType soft = diets.save(new DietType("Blanda / disfagia", "Texturas modificadas para dificultad al tragar",
                "Todo procesado o picado fino; líquidos espesados", 1700, true));
        DietType light = diets.save(new DietType("Hipocalórica", "Control de peso", "Porciones reducidas", 1500, false));
        List<DietType> dietList = List.of(normal, lowSalt, diabetic, soft, light);

        // ---- residents ------------------------------------------------------------------------
        record Seed(String first, String last, int year, String diagnoses, String allergies, String mobility,
                    List<Medication> meds, DietType diet, int doctor) {}
        List<Seed> seeds = List.of(
                new Seed("Rosa", "Fernández", 1938, "Hipertensión arterial", "Penicilina", "Camina con bastón",
                        List.of(new Medication("Enalapril 10 mg", "1 comprimido", "08:00 y 20:00")), lowSalt, 1),
                new Seed("Héctor", "Gauna", 1941, "Diabetes tipo 2; hipertensión", null, "Independiente",
                        List.of(new Medication("Metformina 850 mg", "1 comprimido", "con almuerzo y cena"),
                                new Medication("Enalapril 10 mg", "1 comprimido", "08:00")), diabetic, 0),
                new Seed("Elsa", "Quiroga", 1936, "Enfermedad de Parkinson", null, "Andador",
                        List.of(new Medication("Levodopa/carbidopa 250/25", "1/2 comprimido", "08:00, 14:00 y 20:00")), soft, 3),
                new Seed("Alberto", "Medina", 1944, "Insuficiencia cardíaca leve", "Ibuprofeno", "Independiente",
                        List.of(new Medication("Furosemida 40 mg", "1 comprimido", "08:00"),
                                new Medication("Atorvastatina 20 mg", "1 comprimido", "22:00")), lowSalt, 1),
                new Seed("Nélida", "Aquino", 1933, "Deterioro cognitivo leve", null, "Silla de ruedas",
                        List.of(new Medication("Donepecilo 5 mg", "1 comprimido", "21:00")), soft, 2),
                new Seed("Ramón", "Acosta", 1947, "Artrosis de rodilla", null, "Camina con bastón",
                        List.of(new Medication("Paracetamol 500 mg", "1 comprimido", "si hay dolor, cada 8 h")), normal, 0),
                new Seed("Mirta", "Ojeda", 1940, "Hipotiroidismo", "Mariscos", "Independiente",
                        List.of(new Medication("Levotiroxina 75 mcg", "1 comprimido", "07:00 en ayunas")), normal, 2),
                new Seed("Carlos", "Benítez", 1939, "EPOC", null, "Andador",
                        List.of(new Medication("Salbutamol aerosol", "2 disparos", "cada 6 h si hay disnea")), normal, 0),
                new Seed("Irma", "Sosa", 1935, "Diabetes tipo 2", "Sulfas", "Silla de ruedas",
                        List.of(new Medication("Insulina NPH", "12 UI", "antes del desayuno")), diabetic, 2),
                new Seed("Julio", "Ramírez", 1943, "Hipertensión; dislipemia", null, "Independiente",
                        List.of(new Medication("Losartán 50 mg", "1 comprimido", "08:00"),
                                new Medication("Atorvastatina 20 mg", "1 comprimido", "22:00")), light, 1),
                new Seed("Amelia", "Cabrera", 1937, "Osteoporosis", null, "Camina con bastón",
                        List.of(new Medication("Calcio + vitamina D", "1 comprimido", "almuerzo")), normal, 2),
                new Seed("Osvaldo", "Leiva", 1945, "Accidente cerebrovascular (secuela)", null, "Silla de ruedas",
                        List.of(new Medication("Aspirina 100 mg", "1 comprimido", "almuerzo"),
                                new Medication("Enalapril 10 mg", "1 comprimido", "08:00")), soft, 3),
                new Seed("Teresa", "Molina", 1942, "Insomnio; ansiedad", null, "Independiente",
                        List.of(new Medication("Clonazepam 0,5 mg", "1/2 comprimido", "22:00")), normal, 0),
                new Seed("Ernesto", "Vera", 1946, "Diabetes tipo 2", null, "Independiente",
                        List.of(new Medication("Metformina 850 mg", "1 comprimido", "almuerzo")), diabetic, 0),
                new Seed("Dora", "Escobar", 1934, "Hipertensión", null, "Andador",
                        List.of(new Medication("Amlodipina 5 mg", "1 comprimido", "08:00")), lowSalt, 1),
                new Seed("Raúl", "Giménez", 1940, "Artrosis", null, "Camina con bastón", List.of(), normal, 2));
        String[] bloods = {"0+", "A+", "B+", "0-", "A-", "AB+"};
        List<AppUser> nurses = List.of(nurse1, nurse2, nurse3);
        List<Resident> current = new ArrayList<>();
        int roomIndex = 0;
        int bedInRoom = 0;
        for (int i = 0; i < seeds.size(); i++) {
            Seed s = seeds.get(i);
            boolean discharged = i >= 14; // the last two left the residence
            Room room = roomList.get(roomIndex);
            LocalDate admitted = i == 13 ? today.minusDays(1) : today.minusDays(40 + random.nextInt(700));
            Resident r = residents.save(new Resident(s.first(), s.last(), String.valueOf(5_000_000 + random.nextInt(9_000_000)),
                    LocalDate.of(s.year(), 1 + random.nextInt(12), 1 + random.nextInt(28)),
                    "Familiar de " + s.first() + " " + s.last(), "362 4" + (500000 + random.nextInt(400000)), room,
                    doctors.get(s.doctor()), admitted, new BigDecimal(discharged ? "850000" : "950000")));
            r.setAddress("Resistencia, Chaco");
            if (i == 13) {
                // Admitted yesterday: waiting for the manager's review (RSW 1.1.3).
                residents.save(r);
            } else {
                r.confirm(manager.getId(), at(admitted, 11, 0));
            }
            ClinicalData data = new ClinicalData(bloods[i % bloods.length], s.diagnoses(), s.allergies(), s.mobility(),
                    "Ingresó desde su domicilio.", null, s.meds());
            records.create(r, data, reception);
            ResidentDiet previous = residentDiets.save(new ResidentDiet(r.getId(), normal.getId(), admitted,
                    "Dieta inicial", headNurse.getId()));
            if (s.diet() != normal) {
                previous.close(admitted.plusDays(10));
                residentDiets.save(new ResidentDiet(r.getId(), s.diet().getId(), admitted.plusDays(10),
                        "Indicación del médico de cabecera", headNurse.getId()));
            }
            if (discharged) {
                r.discharge(today.minusDays(20 + i), i == 14 ? "Traslado con su familia" : "Internación prolongada");
                residentDiets.findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(r.getId())
                        .ifPresent(d -> d.close(r.getDischargedOn()));
                continue;
            }
            current.add(r);
            assignments.save(new NurseAssignment(nurses.get(i % 3).getId(), r.getId(), admitted));
            bedInRoom++;
            if (bedInRoom >= room.getBeds()) {
                roomIndex++;
                bedInRoom = 0;
            }
        }
        Resident pendingReview = current.get(13);

        // ---- clinical history: versions, care notes and a pending change -----------------------------
        for (Resident r : current) {
            MedicalRecord rec = recordRepo.findByResidentId(r.getId()).orElseThrow();
            for (int d = 14; d >= 1; d -= 2 + random.nextInt(2)) {
                LocalDate day = today.minusDays(d);
                AppUser author = nurses.get((int) (r.getId() % 3));
                careNotes.save(new CareNote(rec.getId(), at(day, 9, random.nextInt(50)), CareNote.Kind.CONTROL,
                        "Control de rutina. " + (random.nextInt(5) == 0 ? "Refiere dolor leve." : "Sin novedades."),
                        110 + random.nextInt(40), 65 + random.nextInt(20), 60 + random.nextInt(30),
                        new BigDecimal("36." + (2 + random.nextInt(6))), author.getId()));
            }
        }
        Resident rosa = current.get(0);
        MedicalRecord rosaRecord = recordRepo.findByResidentId(rosa.getId()).orElseThrow();
        ClinicalData rosaData = records.data(rosaRecord);
        records.update(headNurse, rosa.getId(), new ClinicalData(rosaData.bloodType(), rosaData.diagnoses(),
                rosaData.allergies(), rosaData.mobility(), rosaData.clinicalSummary(),
                "Prefiere caminar después del almuerzo.", rosaData.medications()), rosaRecord.getVersion(),
                "Observaciones de la semana");
        // A nurse proposes raising a dose: it waits for approval (RSW 1.2.7).
        Resident hector = current.get(1);
        MedicalRecord hectorRecord = recordRepo.findByResidentId(hector.getId()).orElseThrow();
        ClinicalData hectorData = records.data(hectorRecord);
        List<Medication> newMeds = new ArrayList<>(hectorData.medications());
        newMeds.set(0, new Medication("Metformina 850 mg", "1 comprimido", "desayuno, almuerzo y cena"));
        records.update(nurses.get(1), hector.getId(), // seed index 1 is assigned to the second nurse
                new ClinicalData(hectorData.bloodType(), hectorData.diagnoses(), hectorData.allergies(),
                        hectorData.mobility(), hectorData.clinicalSummary(), hectorData.observations(), newMeds),
                hectorRecord.getVersion(), "Glucemias altas en los últimos controles; lo indicó la Dra. Ojeda por teléfono");

        // ---- menus: the next week, except tomorrow's menu for the soft diet (triggers RSW 1.3.5) -----
        String[][] dishes = {
                {"Pollo al horno con puré de calabaza", "Sopa de verduras y tortilla de acelga"},
                {"Guiso de lentejas suave", "Pescado al vapor con arroz"},
                {"Milanesa al horno con ensalada", "Zapallitos rellenos"},
                {"Carne magra con puré mixto", "Fideos con salsa liviana"}};
        for (int d = 0; d < 7; d++) {
            LocalDate day = today.plusDays(d);
            for (DietType diet : dietList) {
                if (diet == soft && d == 1) {
                    continue;
                }
                String[] base = dishes[(d + diet.getId().intValue()) % dishes.length];
                String note = switch (diet.getName()) {
                    case "Hiposódica" -> "Sin sal";
                    case "Diabética" -> "Postre: fruta sin azúcar";
                    case "Blanda / disfagia" -> "Procesado; líquidos espesados";
                    case "Hipocalórica" -> "Porción reducida";
                    default -> null;
                };
                boolean noSugar = diet.getName().equals("Diabética");
                boolean blended = diet.getName().startsWith("Blanda");
                menus.save(new Menu(diet.getId(), day, Menu.Meal.BREAKFAST, blended ? "Leche con cereal remojado"
                        : noSugar ? "Infusión con edulcorante y tostadas integrales" : "Infusión con leche y tostadas", null));
                menus.save(new Menu(diet.getId(), day, Menu.Meal.LUNCH, base[0], note));
                menus.save(new Menu(diet.getId(), day, Menu.Meal.SNACK, blended ? "Compota de manzana"
                        : noSugar ? "Yogur descremado sin azúcar" : "Infusión y bizcochuelo casero", null));
                menus.save(new Menu(diet.getId(), day, Menu.Meal.DINNER, base[1], note));
            }
        }

        // ---- inventory ------------------------------------------------------------------------
        Instant now = clock.instant();
        Object[][] meds = {
                {"Enalapril 10 mg", "comprimidos", 180, 60, 300}, {"Metformina 850 mg", "comprimidos", 140, 60, 240},
                {"Levodopa/carbidopa 250/25", "comprimidos", 25, 30, 200}, {"Furosemida 40 mg", "comprimidos", 60, 20, 260},
                {"Atorvastatina 20 mg", "comprimidos", 90, 30, 400}, {"Donepecilo 5 mg", "comprimidos", 40, 15, 180},
                {"Paracetamol 500 mg", "comprimidos", 300, 80, 500}, {"Levotiroxina 75 mcg", "comprimidos", 50, 20, 25},
                {"Salbutamol aerosol", "unidades", 4, 2, 360}, {"Insulina NPH", "frascos", 3, 4, 120},
                {"Losartán 50 mg", "comprimidos", 70, 30, 280}, {"Aspirina 100 mg", "comprimidos", 120, 30, 420},
                {"Clonazepam 0,5 mg", "comprimidos", 45, 20, 300}, {"Amlodipina 5 mg", "comprimidos", 60, 20, 350},
                {"Calcio + vitamina D", "comprimidos", 80, 30, 400}};
        Map<String, Item> itemByName = new HashMap<>();
        for (Object[] m : meds) {
            Item item = items.save(new Item(Kind.MEDICATION, (String) m[0], (String) m[1], (int) m[3],
                    today.plusDays((int) m[4]), null, now));
            item.change((int) m[2], now);
            itemByName.put(item.getName(), item);
        }
        Object[][] food = {{"Leche entera", "litros", 40, 20}, {"Harina de trigo", "kg", 15, 10},
                {"Arroz", "kg", 25, 10}, {"Fideos secos", "kg", 18, 10}, {"Pechuga de pollo", "kg", 12, 15},
                {"Verduras surtidas", "kg", 30, 20}, {"Frutas de estación", "kg", 22, 15},
                {"Edulcorante líquido", "frascos", 3, 4}, {"Espesante para líquidos", "latas", 5, 3}};
        for (Object[] f : food) {
            Item item = items.save(new Item(Kind.FOOD, (String) f[0], (String) f[1], (int) f[3], null, null, now));
            item.change((int) f[2], now);
            itemByName.put(item.getName(), item);
        }
        // Medication given over the last month.
        for (int d = 30; d >= 1; d--) {
            for (Resident r : current.subList(0, 8)) {
                List<Medication> rm = seeds.get(current.indexOf(r)).meds();
                if (rm.isEmpty() || random.nextInt(3) > 0) continue;
                Item item = itemByName.get(rm.get(0).name());
                if (item == null || item.getQuantity() < 2) continue;
                item.change(-1, now);
                movements.save(new Movement(item.getId(), at(today.minusDays(d), 8, 5), -1, Movement.Reason.CONSUMPTION,
                        r.getId(), nurses.get((int) (r.getId() % 3)).getId(), null));
            }
        }

        // ---- suppliers and orders ---------------------------------------------------------------
        Supplier drugstore = suppliers.save(new Supplier("Droguería del Norte", Kind.MEDICATION, "362 4420000",
                "pedidos@drogueria.example", "Av. Alberdi 1200, Resistencia"));
        suppliers.save(new Supplier("Farmacia Central", Kind.MEDICATION, "362 4421111", "ventas@farmacia.example",
                "Pellegrini 350, Resistencia"));
        Supplier grocer = suppliers.save(new Supplier("Distribuidora Chaco Alimentos", Kind.FOOD, "362 4430000",
                "ventas@chacoalimentos.example", "Ruta 11 km 1005"));
        suppliers.save(new Supplier("Verdulería Don Pedro", Kind.FOOD, "362 4431111", null, "Mercado Central, puesto 14"));

        PurchaseOrder urgent = new PurchaseOrder(Kind.MEDICATION, PurchaseOrder.Priority.URGENT,
                "La insulina alcanza para pocos días", headNurse.getId(), now.minusSeconds(3600 * 5));
        urgent.addLine(itemByName.get("Insulina NPH"), 6);
        urgent.addLine(itemByName.get("Levodopa/carbidopa 250/25"), 120);
        orders.save(urgent);

        PurchaseOrder foodOrder = new PurchaseOrder(Kind.FOOD, PurchaseOrder.Priority.LOW, "Compra semanal",
                headCook.getId(), now.minusSeconds(3600 * 30));
        foodOrder.addLine(itemByName.get("Pechuga de pollo"), 20);
        foodOrder.addLine(itemByName.get("Edulcorante líquido"), 6);
        foodOrder.setSupplier(grocer);
        foodOrder.getLines().get(0).setUnitPrice(new BigDecimal("7800"));
        foodOrder.getLines().get(1).setUnitPrice(new BigDecimal("3200"));
        foodOrder.setStatus(PurchaseOrder.Status.PENDING_APPROVAL);
        orders.save(foodOrder);

        PurchaseOrder sent = new PurchaseOrder(Kind.MEDICATION, PurchaseOrder.Priority.LOW, "Reposición mensual",
                headNurse.getId(), now.minusSeconds(3600 * 24 * 4));
        sent.addLine(itemByName.get("Paracetamol 500 mg"), 200);
        sent.addLine(itemByName.get("Enalapril 10 mg"), 120);
        sent.addLine(itemByName.get("Salbutamol aerosol"), 4);
        sent.setSupplier(drugstore);
        sent.getLines().forEach(l -> l.setUnitPrice(new BigDecimal("150")));
        sent.decide(PurchaseOrder.Status.APPROVED, manager.getId(), now.minusSeconds(3600 * 24 * 3), "Ok");
        sent.setStatus(PurchaseOrder.Status.SENT);
        orders.save(sent);

        PurchaseOrder rejected = new PurchaseOrder(Kind.FOOD, PurchaseOrder.Priority.LOW, "Gaseosas para el cumpleaños",
                headCook.getId(), now.minusSeconds(3600 * 24 * 10));
        rejected.addLine(itemByName.get("Frutas de estación"), 10);
        rejected.setSupplier(grocer);
        rejected.decide(PurchaseOrder.Status.REJECTED, manager.getId(), now.minusSeconds(3600 * 24 * 9),
                "Usar el presupuesto del mes que viene");
        orders.save(rejected);

        PurchaseOrder received = new PurchaseOrder(Kind.MEDICATION, PurchaseOrder.Priority.LOW, "Reposición",
                headNurse.getId(), now.minusSeconds(3600 * 24 * 20));
        received.addLine(itemByName.get("Atorvastatina 20 mg"), 60);
        received.setSupplier(drugstore);
        received.getLines().get(0).setUnitPrice(new BigDecimal("210"));
        received.getLines().get(0).setObtained(true);
        received.decide(PurchaseOrder.Status.APPROVED, manager.getId(), now.minusSeconds(3600 * 24 * 19), null);
        received.setStatus(PurchaseOrder.Status.RECEIVED);
        received.setReceivedAt(now.minusSeconds(3600 * 24 * 15));
        orders.save(received);

        // ---- agenda -------------------------------------------------------------------------------
        String[] reasons = {"Control mensual", "Control de presión", "Renovación de recetas", "Control de glucemia",
                "Evaluación neurológica"};
        for (int i = 0; i < 12; i++) {
            Resident r = current.get(i % current.size());
            LocalDate day = today.plusDays(i - 4);
            Appointment a = appointments.save(new Appointment(r.getId(), i % 3 == 0 ? null : r.getPhysician().getId(),
                    at(day, 10 + i % 6, 0), reasons[i % reasons.length], reception.getId()));
            if (day.isBefore(today)) {
                a.setStatus(Appointment.Status.DONE);
                a.setNotes("Sin cambios en la indicación");
            }
        }
        Object[][] acts = {{"Taller de memoria", "Sala de usos múltiples", 12, 2}, {"Música en vivo", "Jardín", 20, 4},
                {"Gimnasia suave", "Sala de usos múltiples", 10, -3}, {"Tarde de cine", "Sala de TV", 15, 6},
                {"Paseo por el Parque 2 de Febrero", "Salida (combi)", 8, 9}};
        for (Object[] a : acts) {
            Activity activity = activities.save(new Activity((String) a[0], null,
                    at(today.plusDays((int) a[3]), 16, 0), (String) a[1], (int) a[2], admin.getId()));
            for (Resident r : current.subList(0, Math.min((int) a[2] - 2, 9))) {
                if (r.getStatus() == Resident.Status.ACTIVE && random.nextBoolean()) {
                    enrollments.save(new Enrollment(activity.getId(), r.getId()));
                }
            }
        }

        // ---- fees: last four months, a few still unpaid ---------------------------------------------
        for (int m = 3; m >= 0; m--) {
            LocalDate period = YearMonth.from(today).minusMonths(m).atDay(1);
            for (Resident r : current) {
                if (r.getStatus() != Resident.Status.ACTIVE || r.getAdmittedOn().isAfter(period.plusMonths(1).minusDays(1))) {
                    continue;
                }
                FeeInvoice invoice = invoices.save(new FeeInvoice(r.getId(), period, r.getMonthlyFee()));
                boolean unpaid = (m == 0 && random.nextInt(3) == 0) || (m == 1 && r == current.get(5));
                if (!unpaid) {
                    BillingController.Method method = BillingController.Method.values()[random.nextInt(2)];
                    invoice.pay(method, reception.getId(), at(period.plusDays(3 + random.nextInt(6)), 11, 0));
                }
            }
        }

        // ---- chat and waiting list ------------------------------------------------------------------
        chat.save(new ChatController.ChatMessage("GENERAL", admin.getId(),
                "Buen día a todos. El viernes viene el técnico a revisar el ascensor de 10 a 12.", at(today.minusDays(1), 9, 0)));
        chat.save(new ChatController.ChatMessage("NURSING", headNurse.getId(),
                "Recuerden registrar los controles de presión de la mañana antes de las 11.", at(today.minusDays(1), 8, 15)));
        chat.save(new ChatController.ChatMessage("NURSING", nurse1.getId(),
                "La Sra. Quiroga durmió mal; lo dejé anotado en la hoja de su ficha.", at(today, 7, 40)));
        chat.save(new ChatController.ChatMessage("KITCHEN", headCook.getId(),
                "Mañana falta cargar el menú de la dieta blanda; lo armo con la jefa.", at(today, 10, 5)));
        waitlist.save(new WaitlistEntry("Carmen Ledesma", "362 4588112 (hija)", "Necesita planta baja",
                at(today.minusDays(12), 10, 0)));
        waitlist.save(new WaitlistEntry("Jorge Ibáñez", "jibanez@example.com", null, at(today.minusDays(3), 17, 0)));

        log.info("Demo: {} residents ({} pending review: {}), {} rooms", current.size(),
                1, pendingReview.fullName(), roomList.size());
    }
}
