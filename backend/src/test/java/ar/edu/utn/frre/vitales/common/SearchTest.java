package ar.edu.utn.frre.vitales.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchTest {

    @Test
    void ignoresAccentsCaseAndOrder() {
        assertThat(Search.words("nunez  ANA")).accepts("Ana María Núñez");
        assertThat(Search.words("Núñez, Ana")).accepts("ana nunez");
        assertThat(Search.words("ana lopez")).rejects("Ana María Núñez");
    }

    @Test
    void anEmptySearchFindsEverything() {
        assertThat(Search.words(null)).accepts("Ana", "");
        assertThat(Search.words("  , ")).accepts("Ana");
    }
}
