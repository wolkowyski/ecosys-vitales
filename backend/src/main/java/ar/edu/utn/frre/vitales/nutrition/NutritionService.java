package ar.edu.utn.frre.vitales.nutrition;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frre.vitales.common.ApiException;
import ar.edu.utn.frre.vitales.common.AuditService;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.ResidentDiet;
import ar.edu.utn.frre.vitales.residents.Resident;
import ar.edu.utn.frre.vitales.residents.ResidentRepositories;
import ar.edu.utn.frre.vitales.users.AppUser;

/** RU3: assigning a diet keeps the previous one in the history (RSW 1.3.4). */
@Service
public class NutritionService {

    private final NutritionRepositories.Diets diets;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final ResidentRepositories.Residents residents;
    private final AuditService audit;
    private final Clock clock;

    public NutritionService(NutritionRepositories.Diets diets, NutritionRepositories.ResidentDiets residentDiets,
                            ResidentRepositories.Residents residents, AuditService audit, Clock clock) {
        this.diets = diets;
        this.residentDiets = residentDiets;
        this.residents = residents;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public ResidentDiet assign(AppUser user, Long residentId, Long dietId, String objective) {
        DietType diet = diets.findById(dietId).orElseThrow(() -> ApiException.notFound("Tipo de alimentación"));
        // Locked: two changes at the same time cannot leave two current diets.
        Resident resident = residents.lock(residentId).orElseThrow(() -> ApiException.notFound("Residente"));
        if (resident.getStatus() == Resident.Status.DISCHARGED) {
            throw ApiException.conflict("El residente está dado de baja");
        }
        LocalDate today = LocalDate.now(clock);
        residentDiets.findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(residentId).ifPresent(current -> {
            if (current.getDietId().equals(dietId)) {
                throw ApiException.conflict("El residente ya tiene asignada esa alimentación");
            }
            current.close(today);
        });
        ResidentDiet assignment = residentDiets.save(new ResidentDiet(residentId, diet.getId(), today, objective,
                user.getId()));
        audit.record(user.getId(), "assign_diet", "resident", residentId,
                Map.of("diet", diet.getName(), "objective", objective == null ? "" : objective));
        return assignment;
    }

    /** The resident left: the current diet ends today. */
    @Transactional
    public void end(Long residentId) {
        residentDiets.findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(residentId)
                .ifPresent(current -> current.close(LocalDate.now(clock)));
    }
}
