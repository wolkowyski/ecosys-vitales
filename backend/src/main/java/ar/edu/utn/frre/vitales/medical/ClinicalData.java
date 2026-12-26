package ar.edu.utn.frre.vitales.medical;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The editable content of a medical record ("ficha médica"). Blood type, diagnoses, allergies
 * and medication are <b>sensitive</b>: when a nurse changes them the change waits for the
 * approval of the manager or the head nurse (RSW 1.2.7, RU5).
 */
public record ClinicalData(
        @Size(max = 5) String bloodType,
        String diagnoses,
        String allergies,
        @Size(max = 60) String mobility,
        String clinicalSummary,
        String observations,
        List<@Valid Medication> medications) {

    public record Medication(@NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 60) String dose,
                             @NotBlank @Size(max = 120) String schedule) {}

    public static final ClinicalData EMPTY = new ClinicalData(null, null, null, null, null, null, List.of());
    public static final List<String> SENSITIVE = List.of("bloodType", "diagnoses", "allergies", "medications");

    public ClinicalData {
        medications = medications == null ? List.of() : List.copyOf(medications);
    }

    Map<String, Object> asMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("bloodType", bloodType);
        map.put("diagnoses", diagnoses);
        map.put("allergies", allergies);
        map.put("mobility", mobility);
        map.put("clinicalSummary", clinicalSummary);
        map.put("observations", observations);
        map.put("medications", medications);
        return map;
    }

    /** Names of the fields whose value differs from {@code other}. */
    public List<String> changedFields(ClinicalData other) {
        List<String> changed = new ArrayList<>();
        Map<String, Object> mine = asMap();
        Map<String, Object> theirs = other.asMap();
        mine.forEach((k, v) -> {
            if (!Objects.equals(blankToNull(v), blankToNull(theirs.get(k)))) {
                changed.add(k);
            }
        });
        return changed;
    }

    /** This data with the sensitive fields taken from {@code source}. */
    public ClinicalData withSensitiveFrom(ClinicalData source) {
        return new ClinicalData(source.bloodType, source.diagnoses, source.allergies, mobility, clinicalSummary,
                observations, source.medications);
    }

    /** This data with the non-sensitive fields taken from {@code source}. */
    public ClinicalData withNonSensitiveFrom(ClinicalData source) {
        return new ClinicalData(bloodType, diagnoses, allergies, source.mobility, source.clinicalSummary,
                source.observations, medications);
    }

    private static Object blankToNull(Object value) {
        return value instanceof String s && s.isBlank() ? null : value;
    }
}
