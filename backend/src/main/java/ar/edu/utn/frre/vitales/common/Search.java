package ar.edu.utn.frre.vitales.common;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Predicate;

/** Text search that ignores case, accents and word order: "fernandez rosa" finds "Rosa Fernández". */
public final class Search {

    private Search() {
    }

    /** True for the texts that contain every word of {@code query}; an empty query accepts them all. */
    public static Predicate<String> words(String query) {
        String[] words = fold(query == null ? "" : query).trim().split("[\\s,]+");
        return text -> {
            String folded = fold(text);
            return Arrays.stream(words).allMatch(folded::contains);
        };
    }

    private static String fold(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
