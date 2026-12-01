package ar.edu.utn.frre.vitales.nutrition;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.Menu;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.ResidentDiet;

public final class NutritionRepositories {

    private NutritionRepositories() {
    }

    public interface Diets extends JpaRepository<DietType, Long> {
        List<DietType> findAllByOrderByNameAsc();

        boolean existsByNameIgnoreCase(String name);
    }

    public interface ResidentDiets extends JpaRepository<ResidentDiet, Long> {
        Optional<ResidentDiet> findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(Long residentId);

        List<ResidentDiet> findByResidentIdOrderByStartDateDesc(Long residentId);

        List<ResidentDiet> findByEndDateIsNullAndResidentIdIn(Collection<Long> residentIds);
    }

    public interface Menus extends JpaRepository<Menu, Long> {
        List<Menu> findByDayBetweenOrderByDayAscMealAsc(LocalDate from, LocalDate to);

        Optional<Menu> findByDietIdAndDayAndMeal(Long dietId, LocalDate day, Menu.Meal meal);

        boolean existsByDietIdAndDay(Long dietId, LocalDate day);
    }
}
