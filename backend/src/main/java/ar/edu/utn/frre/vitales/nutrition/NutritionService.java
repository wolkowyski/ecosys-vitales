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
import ar.edu.utn.frre.vitales.users.AppUser;

/** RU3: assigning a diet keeps the previous one in the history (RSW 1.3.4). */
@Service
public class NutritionService {

    private final NutritionRepositories.Diets diets;
    private final NutritionRepositories.ResidentDiets residentDiets;
    private final AuditService audit;
    private final Clock clock;

    public NutritionService(NutritionRepositories.Diets diets, NutritionRepositories.ResidentDiets residentDiets,
                            AuditService audit, Clock clock) {
        this.diets = diets;
        this.residentDiets = residentDiets;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public ResidentDiet assign(AppUser user, Long residentId, Long dietId, String objective) {
        DietType diet = diets.findById(dietId).orElseThrow(() -> ApiException.notFound("Tipo de alimentación"));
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
}
