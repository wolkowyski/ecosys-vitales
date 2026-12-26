package ar.edu.utn.frre.vitales.nutrition;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.DietType;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.Menu;
import ar.edu.utn.frre.vitales.nutrition.NutritionEntities.ResidentDiet;

public final class NutritionRepositories {

    private NutritionRepositories() {
    }

    public interface Diets extends JpaRepository<DietType, Long> {
        List<DietType> findAllByOrderByNameAsc();

        Optional<DietType> findByNameIgnoreCase(String name);

        /** Special diets that somebody follows and that have nothing planned for {@code day}. */
        @Query("""
                select d.name from DietType d where d.special = true
                and exists (select 1 from ResidentDiet r where r.dietId = d.id and r.endDate is null)
                and not exists (select 1 from Menu m where m.dietId = d.id and m.day = :day)
                order by d.name""")
        List<String> specialInUseWithoutMenu(LocalDate day);
    }

    public interface ResidentDiets extends JpaRepository<ResidentDiet, Long> {
        Optional<ResidentDiet> findFirstByResidentIdAndEndDateIsNullOrderByStartDateDesc(Long residentId);

        List<ResidentDiet> findByResidentIdOrderByStartDateDescIdDesc(Long residentId);

        List<ResidentDiet> findByEndDateIsNullAndResidentIdIn(Collection<Long> residentIds);
    }

    public interface Menus extends JpaRepository<Menu, Long> {
        List<Menu> findByDayBetweenOrderByDayAscMealAsc(LocalDate from, LocalDate to);

        Optional<Menu> findByDietIdAndDayAndMeal(Long dietId, LocalDate day, Menu.Meal meal);
    }
}
