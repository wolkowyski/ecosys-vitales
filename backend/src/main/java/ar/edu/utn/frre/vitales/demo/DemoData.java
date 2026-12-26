package ar.edu.utn.frre.vitales.demo;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Activity;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Appointment;
import ar.edu.utn.frre.vitales.agenda.AgendaEntities.Enrollment;
import ar.edu.utn.frre.vitales.agenda.AgendaRepositories;
import ar.edu.utn.frre.vitales.billing.FeeInvoice;
import ar.edu.utn.frre.vitales.billing.FeeInvoiceRepository;
import ar.edu.utn.frre.vitales.chat.ChatEntities.ChatMessage;
import ar.edu.utn.frre.vitales.chat.ChatRepositories;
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
    private final AgendaRepositories.Appointments appointments;
    private final AgendaRepositories.Activities activities;
    private final AgendaRepositories.Enrollments enrollments;
    private final FeeInvoiceRepository invoices;
    private final ChatRepositories.Messages chat;
    private final Clock clock;

    public DemoData(AppProperties properties, TransactionTemplate tx, AppUserRepository users, PasswordEncoder passwords,
                    ResidentRepositories.Rooms rooms, ResidentRepositories.Physicians physicians,
                    ResidentRepositories.Residents residents, ResidentRepositories.Assignments assignments,
                    ResidentRepositories.Waitlist waitlist, NutritionRepositories.Diets diets,
                    NutritionRepositories.ResidentDiets residentDiets, NutritionRepositories.Menus menus,
                    MedicalRecordService records, MedicalRepositories.Records recordRepo,
                    MedicalRepositories.CareNotes careNotes, InventoryRepositories.Items items,
                    InventoryRepositories.Movements movements, InventoryRepositories.Suppliers suppliers,
                    InventoryRepositories.Orders orders, AgendaRepositories.Appointments appointments,
                    AgendaRepositories.Activities activities, AgendaRepositories.Enrollments enrollments,
                    FeeInvoiceRepository invoices, ChatRepositories.Messages chat, Clock clock) {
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
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.demo() || users.count() > 0) {
            return;
        }
        tx.executeWithoutResult(s -> new Loader().load());
        log.info("Demo data loaded. Users: gerente, jefa, enfermero, cocina, cocinero, recepcion, administracion "
                + "(password \"{}\")", PASSWORD);
    }

    /** One resident of the demo: who they are, their clinical data and which diet and doctor (by position) they have. */
    private record Seed(String first, String last, int year, String diagnoses, String allergies, String mobility,
                        List<Medication> meds, String diet, int doctor) {}

    private static final String GENERAL = "General";
    private static final String LOW_SALT = "Hiposódica";
    private static final String DIABETIC = "Diabética";
    private static final String SOFT = "Blanda / disfagia";
    private static final String LIGHT = "Hipocalórica";

    private static Medication med(String name, String dose, String schedule) {
        return new Medication(name, dose, schedule);
    }

    private static final List<Seed> SEEDS = List.of(
            new Seed("Rosa", "Fernández", 1938, "Hipertensión arterial", "Penicilina", "Camina con bastón",
                    List.of(med("Enalapril 10 mg", "1 comprimido", "08:00 y 20:00")), LOW_SALT, 1),
            new Seed("Héctor", "Gauna", 1941, "Diabetes tipo 2; hipertensión", null, "Independiente",
                    List.of(med("Metformina 850 mg", "1 comprimido", "con almuerzo y cena"),
                            med("Enalapril 10 mg", "1 comprimido", "08:00")), DIABETIC, 0),
            new Seed("Elsa", "Quiroga", 1936, "Enfermedad de Parkinson", null, "Andador",
                    List.of(med("Levodopa/carbidopa 250/25", "1/2 comprimido", "08:00, 14:00 y 20:00")), SOFT, 3),
            new Seed("Alberto", "Medina", 1944, "Insuficiencia cardíaca leve", "Ibuprofeno", "Independiente",
                    List.of(med("Furosemida 40 mg", "1 comprimido", "08:00"),
                            med("Atorvastatina 20 mg", "1 comprimido", "22:00")), LOW_SALT, 1),
            new Seed("Nélida", "Aquino", 1933, "Deterioro cognitivo leve", null, "Silla de ruedas",
                    List.of(med("Donepecilo 5 mg", "1 comprimido", "21:00")), SOFT, 2),
            new Seed("Ramón", "Acosta", 1947, "Artrosis de rodilla", null, "Camina con bastón",
                    List.of(med("Paracetamol 500 mg", "1 comprimido", "si hay dolor, cada 8 h")), GENERAL, 0),
            new Seed("Mirta", "Ojeda", 1940, "Hipotiroidismo", "Mariscos", "Independiente",
                    List.of(med("Levotiroxina 75 mcg", "1 comprimido", "07:00 en ayunas")), GENERAL, 2),
            new Seed("Carlos", "Benítez", 1939, "EPOC", null, "Andador",
                    List.of(med("Salbutamol aerosol", "2 disparos", "cada 6 h si hay disnea")), GENERAL, 0),
            new Seed("Irma", "Sosa", 1935, "Diabetes tipo 2", "Sulfas", "Silla de ruedas",
                    List.of(med("Insulina NPH", "12 UI", "antes del desayuno")), DIABETIC, 2),
            new Seed("Julio", "Ramírez", 1943, "Hipertensión; dislipemia", null, "Independiente",
                    List.of(med("Losartán 50 mg", "1 comprimido", "08:00"),
                            med("Atorvastatina 20 mg", "1 comprimido", "22:00")), LIGHT, 1),
            new Seed("Amelia", "Cabrera", 1937, "Osteoporosis", null, "Camina con bastón",
                    List.of(med("Calcio + vitamina D", "1 comprimido", "almuerzo")), GENERAL, 2),
            new Seed("Osvaldo", "Leiva", 1945, "Accidente cerebrovascular (secuela)", null, "Silla de ruedas",
                    List.of(med("Aspirina 100 mg", "1 comprimido", "almuerzo"),
                            med("Enalapril 10 mg", "1 comprimido", "08:00")), SOFT, 3),
            new Seed("Teresa", "Molina", 1942, "Insomnio; ansiedad", null, "Independiente",
                    List.of(med("Clonazepam 0,5 mg", "1/2 comprimido", "22:00")), GENERAL, 0),
            new Seed("Ernesto", "Vera", 1946, "Diabetes tipo 2", null, "Independiente",
                    List.of(med("Metformina 850 mg", "1 comprimido", "almuerzo")), DIABETIC, 0),
            new Seed("Dora", "Escobar", 1934, "Hipertensión", null, "Andador",
                    List.of(med("Amlodipina 5 mg", "1 comprimido", "08:00")), LOW_SALT, 1),
            new Seed("Raúl", "Giménez", 1940, "Artrosis", null, "Camina con bastón", List.of(), GENERAL, 2));
    private static final String[] BLOOD_TYPES = {"0+", "A+", "B+", "0-", "A-", "AB+"};

    /** The last two of the list already left the residence, and the one before them arrived yesterday. */
    private static final int LIVING = 14;
    private static final int NEWCOMER = 13;

    /** Everything is relative to today and uses a fixed random seed, so the demo is the same for everybody. */
    private class Loader {

        private final Random random = new Random(2024);
        private final LocalDate today = LocalDate.now(clock);
        private final Instant now = clock.instant();
        private final String passwordHash = passwords.encode(PASSWORD);

        private final AppUser manager = user("gerente", "Dr. Luis Anchorena", Role.MANAGER);
        private final AppUser headNurse = user("jefa", "Lic. Marta Giménez", Role.HEAD_NURSE);
        private final AppUser nurse1 = user("enfermero", "Julián Ríos", Role.NURSE);
        private final AppUser nurse2 = user("enfermera", "Paola Benítez", Role.NURSE);
        private final AppUser nurse3 = user("enfermero3", "Diego Maidana", Role.NURSE);
        private final AppUser headCook = user("cocina", "Ramón Sosa", Role.HEAD_COOK);
        {
            user("cocinero", "Lucía Romero", Role.COOK);
        }
        private final AppUser reception = user("recepcion", "Sofía Acosta", Role.RECEPTIONIST);
        private final AppUser admin = user("administracion", "Lic. Cecilia Pérez", Role.ADMINISTRATIVE);
        private final List<AppUser> nurses = List.of(nurse1, nurse2, nurse3);

        private final Map<String, DietType> dietByName = new LinkedHashMap<>();
        private final Map<String, Item> itemByName = new HashMap<>();
        /** Who lives here now, in the order of SEEDS; nurse {@code i % 3} takes care of resident {@code i}. */
        private final List<Resident> living = new ArrayList<>();

        void load() {
            diets();
            residents();
            careNotes();
            clinicalChanges();
            menus();
            stock();
            medicationGiven();
            orders();
            appointments();
            activities();
            fees();
            chatAndWaitlist();
        }

        private Instant at(LocalDate day, int hour, int minute) {
            return day.atTime(hour, minute).atZone(clock.getZone()).toInstant();
        }

        private AppUser user(String username, String name, Role role) {
            return users.save(new AppUser(username, name, username + "@vitales.example", role, passwordHash, false));
        }

        private AppUser nurseOf(int resident) {
            return nurses.get(resident % nurses.size());
        }

        private void diet(String name, String description, String restrictions, int calories, boolean special) {
            dietByName.put(name, diets.save(new DietType(name, description, restrictions, calories, special)));
        }

        private void diets() {
            diet(GENERAL, "Alimentación general equilibrada", null, 2000, false);
            diet(LOW_SALT, "Para hipertensión e insuficiencia cardíaca",
                    "Sin sal agregada; evitar embutidos y caldos", 1900, true);
            diet(DIABETIC, "Hidratos controlados y repartidos",
                    "Sin azúcar; harinas integrales; fruta con control", 1800, true);
            diet(SOFT, "Texturas modificadas para dificultad al tragar",
                    "Todo procesado o picado fino; líquidos espesados", 1700, true);
            diet(LIGHT, "Control de peso", "Porciones reducidas", 1500, false);
        }

        private List<Room> buildRooms() {
            int[][] floorAndBeds = {{1, 1}, {1, 2}, {1, 2}, {1, 1}, {1, 2}, {2, 2}, {2, 1}, {2, 2}, {2, 1}, {2, 2}};
            List<Room> built = new ArrayList<>();
            for (int[] r : floorAndBeds) {
                built.add(rooms.save(new Room(String.valueOf(r[0] * 100 + built.size() + 1), r[0], r[1])));
            }
            return built;
        }

        private void residents() {
            List<Physician> doctors = physicians.saveAll(List.of(
                    new Physician("Dra. Graciela Ojeda", "Clínica médica", "362 4410021"),
                    new Physician("Dr. Hernán Vera", "Cardiología", "362 4410022"),
                    new Physician("Dra. Silvia Duarte", "Geriatría", "362 4410023"),
                    new Physician("Dr. Pablo Escobar Ríos", "Neurología", "362 4410024")));
            // One entry per bed, so resident i takes bed i; whoever left had one of the last room.
            List<Room> beds = buildRooms().stream().flatMap(r -> Collections.nCopies(r.getBeds(), r).stream()).toList();
            for (int i = 0; i < SEEDS.size(); i++) {
                Seed s = SEEDS.get(i);
                boolean left = i >= LIVING;
                LocalDate admitted = i == NEWCOMER ? today.minusDays(1) : today.minusDays(40 + random.nextInt(700));
                Resident r = residents.save(new Resident(s.first(), s.last(),
                        String.valueOf(5_000_000 + random.nextInt(9_000_000)),
                        LocalDate.of(s.year(), 1 + random.nextInt(12), 1 + random.nextInt(28)),
                        "Familiar de " + s.first() + " " + s.last(), "362 4" + (500000 + random.nextInt(400000)),
                        beds.get(Math.min(i, LIVING)), doctors.get(s.doctor()), admitted,
                        new BigDecimal(left ? "850000" : "950000")));
                r.setAddress("Resistencia, Chaco");
                if (i != NEWCOMER) { // the newcomer is waiting for the manager's review (RSW 1.1.3)
                    r.confirm(manager.getId(), at(admitted, 11, 0));
                }
                records.create(r, new ClinicalData(BLOOD_TYPES[i % BLOOD_TYPES.length], s.diagnoses(), s.allergies(),
                        s.mobility(), "Ingresó desde su domicilio.", null, s.meds()), reception);
                ResidentDiet diet = assignDiet(r, s.diet());
                if (left) {
                    r.discharge(today.minusDays(20 + i), i == LIVING ? "Traslado con su familia" : "Internación prolongada");
                    diet.close(r.getDischargedOn());
                } else {
                    living.add(r);
                    assignments.save(new NurseAssignment(nurseOf(i).getId(), r.getId(), admitted));
                }
            }
        }

        /** Everybody starts with the general diet; the special ones came ten days later. Returns the current one. */
        private ResidentDiet assignDiet(Resident r, String name) {
            ResidentDiet first = residentDiets.save(new ResidentDiet(r.getId(), dietByName.get(GENERAL).getId(),
                    r.getAdmittedOn(), "Dieta inicial", headNurse.getId()));
            if (name.equals(GENERAL)) {
                return first;
            }
            LocalDate change = r.getAdmittedOn().plusDays(10);
            first.close(change);
            return residentDiets.save(new ResidentDiet(r.getId(), dietByName.get(name).getId(), change,
                    "Indicación del médico de cabecera", headNurse.getId()));
        }

        private void careNotes() {
            for (int i = 0; i < living.size(); i++) {
                MedicalRecord record = recordRepo.findByResidentId(living.get(i).getId()).orElseThrow();
                for (int d = 14; d >= 1; d -= 2 + random.nextInt(2)) {
                    careNotes.save(new CareNote(record.getId(), at(today.minusDays(d), 9, random.nextInt(50)),
                            CareNote.Kind.CONTROL,
                            "Control de rutina. " + (random.nextInt(5) == 0 ? "Refiere dolor leve." : "Sin novedades."),
                            110 + random.nextInt(40), 65 + random.nextInt(20), 60 + random.nextInt(30),
                            new BigDecimal("36." + (2 + random.nextInt(6))), nurseOf(i).getId()));
                }
            }
        }

        private void clinicalChanges() {
            Resident rosa = living.get(0);
            MedicalRecord record = recordRepo.findByResidentId(rosa.getId()).orElseThrow();
            ClinicalData data = records.data(record);
            records.update(headNurse, rosa.getId(), new ClinicalData(data.bloodType(), data.diagnoses(), data.allergies(),
                    data.mobility(), data.clinicalSummary(), "Prefiere caminar después del almuerzo.", data.medications()),
                    record.getVersion(), "Observaciones de la semana");
            // A nurse proposes raising a dose: it waits for approval (RSW 1.2.7).
            Resident hector = living.get(1);
            record = recordRepo.findByResidentId(hector.getId()).orElseThrow();
            data = records.data(record);
            List<Medication> raised = new ArrayList<>(data.medications());
            raised.set(0, med("Metformina 850 mg", "1 comprimido", "desayuno, almuerzo y cena"));
            records.update(nurseOf(1), hector.getId(), new ClinicalData(data.bloodType(), data.diagnoses(),
                    data.allergies(), data.mobility(), data.clinicalSummary(), data.observations(), raised),
                    record.getVersion(), "Glucemias altas en los últimos controles; lo indicó la Dra. Ojeda por teléfono");
        }

        /** The next week, except tomorrow's menu for the soft diet, which triggers the reminder of RSW 1.3.5. */
        private void menus() {
            String[][] dishes = {
                    {"Pollo al horno con puré de calabaza", "Sopa de verduras y tortilla de acelga"},
                    {"Guiso de lentejas suave", "Pescado al vapor con arroz"},
                    {"Milanesa al horno con ensalada", "Zapallitos rellenos"},
                    {"Carne magra con puré mixto", "Fideos con salsa liviana"}};
            Map<String, String> notes = Map.of(LOW_SALT, "Sin sal", DIABETIC, "Postre: fruta sin azúcar",
                    SOFT, "Procesado; líquidos espesados", LIGHT, "Porción reducida");
            Map<String, List<String>> breakfastAndSnack = Map.of(
                    SOFT, List.of("Leche con cereal remojado", "Compota de manzana"),
                    DIABETIC, List.of("Infusión con edulcorante y tostadas integrales", "Yogur descremado sin azúcar"));
            List<String> usual = List.of("Infusión con leche y tostadas", "Infusión y bizcochuelo casero");
            for (int d = 0; d < 7; d++) {
                LocalDate day = today.plusDays(d);
                for (DietType diet : dietByName.values()) {
                    if (diet.getName().equals(SOFT) && d == 1) {
                        continue;
                    }
                    String[] main = dishes[(d + diet.getId().intValue()) % dishes.length];
                    List<String> light = breakfastAndSnack.getOrDefault(diet.getName(), usual);
                    String note = notes.get(diet.getName());
                    menus.save(new Menu(diet.getId(), day, Menu.Meal.BREAKFAST, light.get(0), null));
                    menus.save(new Menu(diet.getId(), day, Menu.Meal.LUNCH, main[0], note));
                    menus.save(new Menu(diet.getId(), day, Menu.Meal.SNACK, light.get(1), null));
                    menus.save(new Menu(diet.getId(), day, Menu.Meal.DINNER, main[1], note));
                }
            }
        }

        private void item(Kind kind, String name, String unit, int quantity, int min, LocalDate expiresOn) {
            Item item = items.save(new Item(kind, name, unit, min, expiresOn, null, now));
            item.change(quantity, now);
            itemByName.put(name, item);
        }

        private void medicine(String name, String unit, int quantity, int min, int expiresInDays) {
            item(Kind.MEDICATION, name, unit, quantity, min, today.plusDays(expiresInDays));
        }

        private void food(String name, String unit, int quantity, int min) {
            item(Kind.FOOD, name, unit, quantity, min, null);
        }

        private void stock() {
            String tablets = "comprimidos";
            medicine("Enalapril 10 mg", tablets, 180, 60, 300);
            medicine("Metformina 850 mg", tablets, 140, 60, 240);
            medicine("Levodopa/carbidopa 250/25", tablets, 25, 30, 200);
            medicine("Furosemida 40 mg", tablets, 60, 20, 260);
            medicine("Atorvastatina 20 mg", tablets, 90, 30, 400);
            medicine("Donepecilo 5 mg", tablets, 40, 15, 180);
            medicine("Paracetamol 500 mg", tablets, 300, 80, 500);
            medicine("Levotiroxina 75 mcg", tablets, 50, 20, 25);
            medicine("Salbutamol aerosol", "unidades", 4, 2, 360);
            medicine("Insulina NPH", "frascos", 3, 4, 120);
            medicine("Losartán 50 mg", tablets, 70, 30, 280);
            medicine("Aspirina 100 mg", tablets, 120, 30, 420);
            medicine("Clonazepam 0,5 mg", tablets, 45, 20, 300);
            medicine("Amlodipina 5 mg", tablets, 60, 20, 350);
            medicine("Calcio + vitamina D", tablets, 80, 30, 400);
            food("Leche entera", "litros", 40, 20);
            food("Harina de trigo", "kg", 15, 10);
            food("Arroz", "kg", 25, 10);
            food("Fideos secos", "kg", 18, 10);
            food("Pechuga de pollo", "kg", 12, 15);
            food("Verduras surtidas", "kg", 30, 20);
            food("Frutas de estación", "kg", 22, 15);
            food("Edulcorante líquido", "frascos", 3, 4);
            food("Espesante para líquidos", "latas", 5, 3);
        }

        /** Over the last month, for the first eight residents. */
        private void medicationGiven() {
            for (int d = 30; d >= 1; d--) {
                for (int i = 0; i < 8; i++) {
                    if (random.nextInt(3) > 0) {
                        continue;
                    }
                    Item item = itemByName.get(SEEDS.get(i).meds().getFirst().name());
                    if (item.getQuantity() < 2) {
                        continue;
                    }
                    item.change(-1, now);
                    movements.save(new Movement(item.getId(), at(today.minusDays(d), 8, 5), -1,
                            Movement.Reason.CONSUMPTION, living.get(i).getId(), nurseOf(i).getId(), null));
                }
            }
        }

        private PurchaseOrder order(AppUser head, PurchaseOrder.Priority priority, String notes, int hoursAgo,
                                    Map<String, Integer> lines) {
            Kind kind = head == headNurse ? Kind.MEDICATION : Kind.FOOD;
            PurchaseOrder order = new PurchaseOrder(kind, priority, notes, head.getId(), ago(hoursAgo));
            lines.forEach((name, quantity) -> order.addLine(itemByName.get(name), quantity));
            return orders.save(order);
        }

        private Instant ago(int hours) {
            return now.minus(Duration.ofHours(hours));
        }

        private static void price(PurchaseOrder order, Supplier supplier, int... prices) {
            order.setSupplier(supplier);
            for (int i = 0; i < prices.length; i++) {
                order.getLines().get(i).setUnitPrice(BigDecimal.valueOf(prices[i]));
            }
        }

        private static Map<String, Integer> lines(Object... namesAndQuantities) {
            Map<String, Integer> lines = new LinkedHashMap<>();
            for (int i = 0; i < namesAndQuantities.length; i += 2) {
                lines.put((String) namesAndQuantities[i], (Integer) namesAndQuantities[i + 1]);
            }
            return lines;
        }

        /** One order at each step: just requested, to approve, on its way, rejected and received. */
        private void orders() {
            Supplier drugstore = suppliers.save(new Supplier("Droguería del Norte", Kind.MEDICATION, "362 4420000",
                    "pedidos@drogueria.example", "Av. Alberdi 1200, Resistencia"));
            suppliers.save(new Supplier("Farmacia Central", Kind.MEDICATION, "362 4421111", "ventas@farmacia.example",
                    "Pellegrini 350, Resistencia"));
            Supplier grocer = suppliers.save(new Supplier("Distribuidora Chaco Alimentos", Kind.FOOD, "362 4430000",
                    "ventas@chacoalimentos.example", "Ruta 11 km 1005"));
            suppliers.save(new Supplier("Verdulería Don Pedro", Kind.FOOD, "362 4431111", null,
                    "Mercado Central, puesto 14"));

            order(headNurse, PurchaseOrder.Priority.URGENT, "La insulina alcanza para pocos días", 5,
                    lines("Insulina NPH", 6, "Levodopa/carbidopa 250/25", 120));

            PurchaseOrder toApprove = order(headCook, PurchaseOrder.Priority.LOW, "Compra semanal", 30,
                    lines("Pechuga de pollo", 20, "Edulcorante líquido", 6));
            price(toApprove, grocer, 7800, 3200);
            toApprove.setStatus(PurchaseOrder.Status.PENDING_APPROVAL);

            PurchaseOrder sent = order(headNurse, PurchaseOrder.Priority.LOW, "Reposición mensual", 24 * 4,
                    lines("Paracetamol 500 mg", 200, "Enalapril 10 mg", 120, "Salbutamol aerosol", 4));
            price(sent, drugstore, 150, 150, 150);
            sent.decide(PurchaseOrder.Status.APPROVED, manager.getId(), ago(24 * 3), "Ok");
            sent.setStatus(PurchaseOrder.Status.SENT);

            PurchaseOrder rejected = order(headCook, PurchaseOrder.Priority.LOW, "Gaseosas para el cumpleaños", 24 * 10,
                    lines("Frutas de estación", 10));
            price(rejected, grocer);
            rejected.decide(PurchaseOrder.Status.REJECTED, manager.getId(), ago(24 * 9),
                    "Usar el presupuesto del mes que viene");

            PurchaseOrder received = order(headNurse, PurchaseOrder.Priority.LOW, "Reposición", 24 * 20,
                    lines("Atorvastatina 20 mg", 60));
            price(received, drugstore, 210);
            received.getLines().getFirst().setObtained(true);
            received.decide(PurchaseOrder.Status.APPROVED, manager.getId(), ago(24 * 19), null);
            received.setStatus(PurchaseOrder.Status.RECEIVED);
            received.setReceivedAt(ago(24 * 15));
        }

        private void appointments() {
            String[] reasons = {"Control mensual", "Control de presión", "Renovación de recetas", "Control de glucemia",
                    "Evaluación neurológica"};
            for (int i = 0; i < 12; i++) {
                Resident r = living.get(i);
                LocalDate day = today.plusDays(i - 4);
                Appointment a = appointments.save(new Appointment(r.getId(), i % 3 == 0 ? null : r.getPhysician().getId(),
                        at(day, 10 + i % 6, 0), reasons[i % reasons.length], reception.getId()));
                if (day.isBefore(today)) {
                    a.close(Appointment.Status.DONE, "Sin cambios en la indicación");
                }
            }
        }

        private void activity(String title, String place, int capacity, int inDays) {
            Activity activity = activities.save(new Activity(title, null, at(today.plusDays(inDays), 16, 0), place,
                    capacity, admin.getId()));
            for (Resident r : living.subList(0, Math.min(capacity - 2, 9))) {
                if (random.nextBoolean()) {
                    enrollments.save(new Enrollment(activity.getId(), r.getId()));
                }
            }
        }

        private void activities() {
            activity("Taller de memoria", "Sala de usos múltiples", 12, 2);
            activity("Música en vivo", "Jardín", 20, 4);
            activity("Gimnasia suave", "Sala de usos múltiples", 10, -3);
            activity("Tarde de cine", "Sala de TV", 15, 6);
            activity("Paseo por el Parque 2 de Febrero", "Salida (combi)", 8, 9);
        }

        /** The last four months; one fee of last month and some of this one are still unpaid. */
        private void fees() {
            for (int m = 3; m >= 0; m--) {
                YearMonth month = YearMonth.from(today).minusMonths(m);
                for (Resident r : living) {
                    if (r.getStatus() != Resident.Status.ACTIVE || r.getAdmittedOn().isAfter(month.atEndOfMonth())) {
                        continue;
                    }
                    FeeInvoice invoice = invoices.save(new FeeInvoice(r.getId(), month.atDay(1), r.getMonthlyFee()));
                    if ((m == 0 && random.nextInt(3) == 0) || (m == 1 && r == living.get(5))) {
                        continue;
                    }
                    FeeInvoice.Method method = FeeInvoice.Method.values()[random.nextInt(2)];
                    Instant paidAt = at(month.atDay(4 + random.nextInt(6)), 11, 0);
                    if (paidAt.isBefore(now)) { // in the first days of the month nobody paid yet
                        invoice.pay(method, reception.getId(), paidAt);
                    }
                }
            }
        }

        private void message(String channel, AppUser author, int hoursAgo, String body) {
            chat.save(new ChatMessage(channel, author.getId(), body, ago(hoursAgo)));
        }

        private void chatAndWaitlist() {
            message("GENERAL", admin, 27, "Buen día a todos. El viernes viene el técnico a revisar el ascensor de 10 a 12.");
            message("NURSING", headNurse, 28, "Recuerden registrar los controles de presión de la mañana antes de las 11.");
            message("NURSING", nurse1, 4, "La Sra. Quiroga durmió mal; lo dejé anotado en la hoja de su ficha.");
            message("KITCHEN", headCook, 2, "Mañana falta cargar el menú de la dieta blanda; lo armo con la jefa.");
            waitlist.save(new WaitlistEntry("Carmen Ledesma", "362 4588112 (hija)", "Necesita planta baja",
                    at(today.minusDays(12), 10, 0)));
            waitlist.save(new WaitlistEntry("Jorge Ibáñez", "jibanez@example.com", null, at(today.minusDays(3), 17, 0)));
        }
    }
}
