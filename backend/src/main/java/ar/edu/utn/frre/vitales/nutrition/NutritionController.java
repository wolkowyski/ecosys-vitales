package ar.edu.utn.frre.vitales.nutrition;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.common.Search;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.Menu;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.ResidentDiet;
import ar.edu.utn.frre.vitales.residents.ClinicalAccess;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.security.CurrentUser;
import ar.edu.utn.frre.vitales.users.AppUser;
import ar.edu.utn.frre.vitales.users.UserNames;

/** RU3 (diets for special needs) and RU4 (menus and the kitchen list). */
@RestController
@RequestMapping("/api")
public class NutritionController {

    public record DietIn(@NotBlank @Size(max = 80) String name, String description, @Size(max = 300) String restrictions,
                         @Min(500) @Max(10_000) Integer dailyCalories, boolean special) {}
    public record DietOut(Long id, String name, String description, String restrictions, Integer dailyCalories,
                          boolean special, long residents) {}
    public record Assign(@NotNull Long dietId, @Size(max = 200) String objective) {}
    public record HistoryOut(Long id, String diet, LocalDate startDate, LocalDate endDate, String objective,
                             String assignedBy) {}
    public record MenuIn(@NotNull Long dietId, @NotNull LocalDate day, @NotNull Menu.Meal meal,
                         @NotBlank @Size(max = 300) String dishes, @Size(max = 300) String notes) {}
    public record MenuOut(Long id, Long dietId, String diet, LocalDate day, String meal, String dishes, String notes) {}
    public record KitchenRow(Long residentId, String resident, String room, Long dietId, String diet,
                             String restrictions, boolean special, String objective) {}
    public record KitchenBoard(LocalDate day, List<KitchenRow> residents, List<MenuOut> menus,
                               List<String> dietsWithoutMenu) {}

    private final NutritionRepositories.Diets diets;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final NutritionRepositories.Menus menus;
    private final ResidentRepositories.Residents residents;
    private final ClinicalAccess access;
    private final NutritionService service;
    private final CurrentUser current;
    private final UserNames names;
    private final AuditService audit;
    private final Clock clock;

    public NutritionController(NutritionRepositories.Diets diets, NutritionRepositories.ResidentDiets residentDiets,
                               NutritionRepositories.Menus menus, ResidentRepositories.Residents residents,
                               ClinicalAccess access, NutritionService service, CurrentUser current,
                               UserNames names, AuditService audit, Clock clock) {
        this.diets = diets;
        this.residentDiets = residentDiets;
        this.menus = menus;
        this.residents = residents;
        this.access = access;
        this.service = service;
        this.current = current;
        this.names = names;
        this.audit = audit;
        this.clock = clock;
    }

    // Reception and administration register admissions (RU1), and an admission needs a diet.
    @GetMapping("/diets")
    @PreAuthorize("hasAnyAuthority('kitchen.read', 'residents.write')")
    @Transactional(readOnly = true)
    public List<DietOut> list() {
        Map<Long, Long> counts = currentAssignments().values().stream()
                .collect(Collectors.groupingBy(ResidentDiet::getDietId, Collectors.counting()));
        return diets.findAllByOrderByNameAsc().stream().map(d -> dietOut(d, counts.getOrDefault(d.getId(), 0L))).toList();
    }

    /** CUS "Crear tipo de alimentación" (jefa de enfermería). */
    @PostMapping("/diets")
    @PreAuthorize("hasAuthority('diets.manage')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public DietOut create(@Valid @RequestBody DietIn body) {
        requireFreeName(body.name(), null);
        DietType diet = diets.save(new DietType(body.name().trim(), body.description(), body.restrictions(),
                body.dailyCalories(), body.special()));
        audit.record(current.id(), "create", "diet", diet.getId(), Map.of("name", diet.getName()));
        return dietOut(diet, 0);
    }

    @PutMapping("/diets/{id}")
    @PreAuthorize("hasAuthority('diets.manage')")
    @Transactional
    public DietOut update(@PathVariable Long id, @Valid @RequestBody DietIn body) {
        DietType diet = diets.findById(id).orElseThrow(() -> ApiException.notFound("Tipo de alimentación"));
        requireFreeName(body.name(), id);
        diet.update(body.name().trim(), body.description(), body.restrictions(), body.dailyCalories(), body.special());
        audit.record(current.id(), "update", "diet", id, Map.of("name", diet.getName()));
        return dietOut(diet, currentAssignments().values().stream().filter(a -> a.getDietId().equals(id)).count());
    }

    private void requireFreeName(String name, Long ownId) {
        diets.findByNameIgnoreCase(name.trim()).filter(d -> !d.getId().equals(ownId)).ifPresent(d -> {
            throw ApiException.conflict("Ya existe un tipo de alimentación con ese nombre");
        });
    }

    private static DietOut dietOut(DietType d, long residents) {
        return new DietOut(d.getId(), d.getName(), d.getDescription(), d.getRestrictions(), d.getDailyCalories(),
                d.isSpecial(), residents);
    }

    /** RSW 1.3.1: the head nurse assigns the diet; the previous one stays in the history. */
    @PostMapping("/residents/{id}/diet")
    @PreAuthorize("hasAuthority('diets.manage')")
    public HistoryOut assign(@PathVariable Long id, @Valid @RequestBody Assign body) {
        AppUser user = current.get();
        ResidentDiet assignment = service.assign(user, id, body.dietId(), body.objective());
        return new HistoryOut(assignment.getId(), diets.findById(body.dietId()).orElseThrow().getName(),
                assignment.getStartDate(), null, assignment.getObjective(), user.getFullName());
    }

    /** RSW 1.3.4: diets assigned to a resident over time. Part of the resident's file, so whoever opens it can read it. */
    @GetMapping("/residents/{id}/diet-history")
    @PreAuthorize("hasAuthority('residents.read')")
    @Transactional(readOnly = true)
    public List<HistoryOut> history(@PathVariable Long id) {
        access.require(current.get(), id);
        Map<Long, String> dietNames = diets.findAll().stream().collect(Collectors.toMap(DietType::getId, DietType::getName));
        Map<Long, String> userNames = names.all();
        return residentDiets.findByResidentIdOrderByStartDateDescIdDesc(id).stream()
                .map(r -> new HistoryOut(r.getId(), dietNames.get(r.getDietId()), r.getStartDate(), r.getEndDate(),
                        r.getObjective(), userNames.get(r.getAssignedBy())))
                .toList();
    }

    @GetMapping("/menus")
    @PreAuthorize("hasAuthority('kitchen.read')")
    @Transactional(readOnly = true)
    public List<MenuOut> menus(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        Map<Long, String> dietNames = diets.findAll().stream().collect(Collectors.toMap(DietType::getId, DietType::getName));
        return menus.findByDayBetweenOrderByDayAscMealAsc(from, to).stream().map(m -> menuOut(m, dietNames)).toList();
    }

    /** RSW 1.3.2: create or replace the menu of a diet for one meal of one day. */
    @PutMapping("/menus")
    @PreAuthorize("hasAuthority('menus.write')")
    @Transactional
    public MenuOut saveMenu(@Valid @RequestBody MenuIn body) {
        DietType diet = diets.findById(body.dietId()).orElseThrow(() -> ApiException.notFound("Tipo de alimentación"));
        Menu menu = menus.findByDietIdAndDayAndMeal(body.dietId(), body.day(), body.meal()).orElse(null);
        if (menu == null) {
            menu = menus.save(new Menu(diet.getId(), body.day(), body.meal(), body.dishes(), body.notes()));
        } else {
            menu.setDishes(body.dishes());
            menu.setNotes(body.notes());
        }
        audit.record(current.id(), "save", "menu", menu.getId(),
                Map.of("diet", diet.getName(), "day", body.day().toString(), "meal", body.meal().name()));
        return menuOut(menu, Map.of(diet.getId(), diet.getName()));
    }

    /**
     * RU4: what the kitchen must cook today, per resident. Shows the diet and its restrictions
     * but no clinical data. Filters by name, diet or special needs (RSW 1.4.1).
     */
    @GetMapping("/kitchen")
    @PreAuthorize("hasAuthority('kitchen.read')")
    @Transactional(readOnly = true)
    public KitchenBoard kitchen(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day,
                                @RequestParam(required = false) String q,
                                @RequestParam(required = false) Long dietId,
                                @RequestParam(defaultValue = "false") boolean specialOnly) {
        LocalDate date = day == null ? LocalDate.now(clock) : day;
        Map<Long, DietType> dietById = diets.findAll().stream().collect(Collectors.toMap(DietType::getId, Function.identity()));
        Map<Long, ResidentDiet> assignment = currentAssignments();
        Predicate<String> matches = Search.words(q);
        String room = q == null ? "" : q.trim();
        List<KitchenRow> rows = residents.findByStatusInOrderByLastNameAscFirstNameAsc(
                        List.of(Resident.Status.ACTIVE, Resident.Status.PENDING_REVIEW)).stream()
                .filter(r -> assignment.containsKey(r.getId()))
                .map(r -> {
                    ResidentDiet a = assignment.get(r.getId());
                    DietType d = dietById.get(a.getDietId());
                    return new KitchenRow(r.getId(), r.listName(), r.roomNumber(), d.getId(), d.getName(),
                            d.getRestrictions(), d.isSpecial(), a.getObjective());
                })
                .filter(k -> dietId == null || k.dietId().equals(dietId))
                .filter(k -> !specialOnly || k.special())
                .filter(k -> matches.test(k.resident()) || k.room().equalsIgnoreCase(room) || matches.test(k.diet())
                        || (k.restrictions() != null && matches.test(k.restrictions())))
                .sorted(Comparator.comparing(KitchenRow::diet).thenComparing(KitchenRow::resident))
                .toList();
        Map<Long, String> dietNames = dietById.values().stream().collect(Collectors.toMap(DietType::getId, DietType::getName));
        List<MenuOut> todays = menus.findByDayBetweenOrderByDayAscMealAsc(date, date).stream()
                .map(m -> menuOut(m, dietNames)).toList();
        List<String> withoutMenu = rows.stream().map(KitchenRow::dietId).distinct()
                .filter(id -> todays.stream().noneMatch(m -> m.dietId().equals(id))).map(dietNames::get).sorted()
                .toList();
        return new KitchenBoard(date, rows, todays, withoutMenu);
    }

    private Map<Long, ResidentDiet> currentAssignments() {
        List<Long> ids = residents.findByStatusInOrderByLastNameAscFirstNameAsc(
                List.of(Resident.Status.ACTIVE, Resident.Status.PENDING_REVIEW)).stream().map(Resident::getId).toList();
        return residentDiets.findByEndDateIsNullAndResidentIdIn(ids).stream()
                .collect(Collectors.toMap(ResidentDiet::getResidentId, Function.identity(), (a, b) -> a));
    }

    private static MenuOut menuOut(Menu m, Map<Long, String> dietNames) {
        return new MenuOut(m.getId(), m.getDietId(), dietNames.get(m.getDietId()), m.getDay(), m.getMeal().name(),
                m.getDishes(), m.getNotes());
    }
}
