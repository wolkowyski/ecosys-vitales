package ar.edu.utn.frre.vitales.nutrition;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** "TIPO DE ALIMENTACIÓN" (fecha de inicio, fecha de fin, objetivo) split into the diet and its assignment. */
public final class NutritionEntities {

    private NutritionEntities() {
    }

    @Entity(name = "DietType")
    @Table(name = "diet_type")
    public static class DietType {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        private String name;
        private String description;
        private String restrictions;
        @Column(name = "daily_calories")
        private Integer dailyCalories;
        private boolean special;

        protected DietType() {
        }

        public DietType(String name, String description, String restrictions, Integer dailyCalories, boolean special) {
            update(name, description, restrictions, dailyCalories, special);
        }

        public void update(String name, String description, String restrictions, Integer dailyCalories,
                           boolean special) {
            this.name = name;
            this.description = description;
            this.restrictions = restrictions;
            this.dailyCalories = dailyCalories;
            this.special = special;
        }

        public Long getId() { return id; }
        public String getName() { return name; }
        public String getDescription() { return description; }
        public String getRestrictions() { return restrictions; }
        public Integer getDailyCalories() { return dailyCalories; }
        public boolean isSpecial() { return special; }
    }

    @Entity(name = "ResidentDiet")
    @Table(name = "resident_diet")
    public static class ResidentDiet {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "resident_id")
        private Long residentId;
        @Column(name = "diet_id")
        private Long dietId;
        @Column(name = "start_date")
        private LocalDate startDate;
        @Column(name = "end_date")
        private LocalDate endDate;
        private String objective;
        @Column(name = "assigned_by")
        private Long assignedBy;

        protected ResidentDiet() {
        }

        public ResidentDiet(Long residentId, Long dietId, LocalDate startDate, String objective, Long assignedBy) {
            this.residentId = residentId;
            this.dietId = dietId;
            this.startDate = startDate;
            this.objective = objective;
            this.assignedBy = assignedBy;
        }

        public Long getId() { return id; }
        public Long getResidentId() { return residentId; }
        public Long getDietId() { return dietId; }
        public LocalDate getStartDate() { return startDate; }
        public LocalDate getEndDate() { return endDate; }
        public void close(LocalDate on) { this.endDate = on; }
        public String getObjective() { return objective; }
        public Long getAssignedBy() { return assignedBy; }
    }

    @Entity(name = "Menu")
    @Table(name = "menu")
    public static class Menu {
        public enum Meal { BREAKFAST, LUNCH, SNACK, DINNER }

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
        @Column(name = "diet_id")
        private Long dietId;
        private LocalDate day;
        @Enumerated(EnumType.STRING)
        private Meal meal;
        private String dishes;
        private String notes;

        protected Menu() {
        }

        public Menu(Long dietId, LocalDate day, Meal meal, String dishes, String notes) {
            this.dietId = dietId;
            this.day = day;
            this.meal = meal;
            this.dishes = dishes;
            this.notes = notes;
        }

        public Long getId() { return id; }
        public Long getDietId() { return dietId; }
        public LocalDate getDay() { return day; }
        public Meal getMeal() { return meal; }
        public String getDishes() { return dishes; }
        public void setDishes(String dishes) { this.dishes = dishes; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }
}
