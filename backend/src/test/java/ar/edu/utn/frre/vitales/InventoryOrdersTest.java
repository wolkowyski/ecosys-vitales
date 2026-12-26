package ar.edu.utn.frre.vitales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** RU3 / RU8: stock of medication and food, and the purchase order flow (CUS "Solicitar / Realizar pedido"). */
class InventoryOrdersTest extends ApiTest {

    private long newItem(String user, String kind, String name, int quantity, int min) {
        Response r = post(user, "/api/inventory", Map.of("kind", kind, "name", name, "unit", "unidades",
                "quantity", quantity, "minQuantity", min));
        assertThat(r.status()).isEqualTo(201);
        return r.get("id").asLong();
    }

    private int quantity(String user, long itemId) {
        return get(user, "/api/inventory").body().valueStream().filter(i -> i.get("id").asLong() == itemId)
                .findFirst().orElseThrow().get("quantity").asInt();
    }

    @Test
    void eachAreaOnlyHandlesItsOwnStock() {
        long med = newItem("jefa", "MEDICATION", "Enalapril 10 mg (test)", 30, 10);
        assertThat(post("cocinero", "/api/inventory/" + med + "/consume", Map.of("quantity", 1)).status())
                .isEqualTo(403);
        assertThat(post("cocinero", "/api/inventory", Map.of("kind", "MEDICATION", "name", "X", "unit", "u",
                "quantity", 1, "minQuantity", 0)).status()).isEqualTo(403);
        Response over = post("enfermero", "/api/inventory/" + med + "/consume", Map.of("quantity", 31));
        assertThat(over.status()).isEqualTo(409);
        assertThat(over.detail()).contains("No alcanza");
        assertThat(quantity("jefa", med)).isEqualTo(30);
    }

    @Test
    void lowStockWarnsTheHeadOfTheAreaOncePerDay() {
        long med = newItem("jefa", "MEDICATION", "Losartán 50 mg (test)", 12, 10);
        assertThat(post("enfermero", "/api/inventory/" + med + "/consume", Map.of("quantity", 3)).get("low")
                .asBoolean()).isTrue();
        post("enfermero", "/api/inventory/" + med + "/consume", Map.of("quantity", 1));
        long warnings = texts(get("jefa", "/api/notifications?limit=200").body(), "title").stream()
                .filter(t -> t.equals("Stock bajo: Losartán 50 mg (test)")).count();
        assertThat(warnings).isEqualTo(1);
    }

    /**
     * RNF concurrency: twenty nurses take the last ten units at the same time. The row lock makes
     * exactly ten succeed and the stock never goes below zero.
     */
    @Test
    void concurrentConsumptionNeverOversells() {
        long med = newItem("jefa", "MEDICATION", "Paracetamol 500 mg (concurrencia)", 10, 0);
        token("enfermero");
        token("enfermera");
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            String user = i % 2 == 0 ? "enfermero" : "enfermera";
            calls.add(() -> post(user, "/api/inventory/" + med + "/consume", Map.of("quantity", 1)).status());
        }
        List<Integer> statuses = atOnce(calls);
        assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(10);
        assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(10);
        assertThat(quantity("jefa", med)).isZero();
        long consumed = get("jefa", "/api/inventory/movements?itemId=" + med).body().valueStream()
                .filter(m -> m.get("item").asString().contains("concurrencia"))
                .filter(m -> m.get("reason").asString().equals("CONSUMPTION")).count();
        assertThat(consumed).isEqualTo(10);
    }

    @Test
    void ru8_orderFromRequestToReception() {
        long item = newItem("jefa", "MEDICATION", "Omeprazol 20 mg (pedido)", 5, 20);
        long other = newItem("jefa", "MEDICATION", "Atenolol 50 mg (pedido)", 5, 20);

        // Only the head nurse orders medication; the kitchen cannot.
        assertThat(post("cocina", "/api/orders", Map.of("kind", "MEDICATION", "priority", "LOW",
                "lines", List.of(Map.of("itemId", item, "quantity", 10)))).status()).isEqualTo(403);
        Response requested = post("jefa", "/api/orders", Map.of("kind", "MEDICATION", "priority", "URGENT",
                "notes", "Faltan para la semana", "lines", List.of(Map.of("itemId", item, "quantity", 40),
                        Map.of("itemId", other, "quantity", 30))));
        assertThat(requested.status()).isEqualTo(201);
        assertThat(requested.get("status").asString()).isEqualTo("REQUESTED");
        long id = requested.get("id").asLong();
        assertThat(texts(get("administracion", "/api/notifications").body(), "title"))
                .contains("URGENTE: Pedido de medicamentos #" + id);

        // Administration picks a supplier of the right kind and prices.
        JsonNode suppliers = get("administracion", "/api/suppliers").body();
        long food = suppliers.valueStream().filter(s -> s.get("kind").asString().equals("FOOD")).findFirst()
                .orElseThrow().get("id").asLong();
        long pharmacy = suppliers.valueStream().filter(s -> s.get("kind").asString().equals("MEDICATION"))
                .findFirst().orElseThrow().get("id").asLong();
        assertThat(post("administracion", "/api/orders/" + id + "/process", Map.of("supplierId", food)).status())
                .isEqualTo(422);
        JsonNode lines = requested.get("lines");
        Response processed = post("administracion", "/api/orders/" + id + "/process", Map.of("supplierId", pharmacy,
                "prices", List.of(Map.of("lineId", lines.get(0).get("id").asLong(), "unitPrice", 150),
                        Map.of("lineId", lines.get(1).get("id").asLong(), "unitPrice", 200))));
        assertThat(processed.get("status").asString()).isEqualTo("PENDING_APPROVAL");
        assertThat(processed.get("total").asInt()).isEqualTo(40 * 150 + 30 * 200);

        // The manager approves; it cannot be sent before that nor approved twice.
        assertThat(post("administracion", "/api/orders/" + id + "/approve", null).status()).isEqualTo(403);
        assertThat(post("administracion", "/api/orders/" + id + "/send", null).status()).isEqualTo(409);
        assertThat(post("gerente", "/api/orders/" + id + "/approve", Map.of("note", "Dale")).get("status")
                .asString()).isEqualTo("APPROVED");
        assertThat(post("gerente", "/api/orders/" + id + "/approve", null).status()).isEqualTo(409);
        assertThat(post("administracion", "/api/orders/" + id + "/send", null).get("status").asString())
                .isEqualTo("SENT");

        // RSW 1.8.2: every line is marked before closing; only the obtained ones enter the stock.
        long first = lines.get(0).get("id").asLong();
        long second = lines.get(1).get("id").asLong();
        patch("administracion", "/api/orders/" + id + "/lines/" + first, Map.of("obtained", true));
        assertThat(post("administracion", "/api/orders/" + id + "/receive", null).status()).isEqualTo(422);
        patch("administracion", "/api/orders/" + id + "/lines/" + second, Map.of("obtained", false));
        Response received = post("administracion", "/api/orders/" + id + "/receive", null);
        assertThat(received.get("status").asString()).isEqualTo("RECEIVED");
        assertThat(quantity("jefa", item)).isEqualTo(45);
        assertThat(quantity("jefa", other)).isEqualTo(5);
        assertThat(texts(get("jefa", "/api/notifications").body(), "title")).contains("Llegó el pedido #" + id);
    }

    @Test
    void onlyWhoCaresForAResidentSeesWhichMedicineTheyTook() {
        List<String> kitchen = texts(get("cocinero", "/api/inventory/movements").body(), "resident");
        assertThat(kitchen).isNotEmpty().allMatch(name -> name.isEmpty() || name.equals("(reservado)"));

        List<String> mine = get("enfermero", "/api/residents").body().valueStream()
                .map(r -> r.get("firstName").asString() + " " + r.get("lastName").asString()).toList();
        List<String> nurse = texts(get("enfermero", "/api/inventory/movements").body(), "resident");
        assertThat(nurse).contains("(reservado)").containsAnyElementsOf(mine)
                .allMatch(name -> name.isEmpty() || name.equals("(reservado)") || mine.contains(name));
        assertThat(texts(get("jefa", "/api/inventory/movements").body(), "resident")).doesNotContain("(reservado)");
    }

    @Test
    void anOrderIsReceivedByItsAreaOrByAdministration() {
        JsonNode sent = get("jefa", "/api/orders").body().valueStream()
                .filter(o -> o.get("status").asString().equals("SENT")).findFirst().orElseThrow();
        String line = "/api/orders/" + sent.get("id").asLong() + "/lines/" + sent.get("lines").get(0).get("id").asLong();
        assertThat(patch("cocina", line, Map.of("obtained", true)).status()).isEqualTo(403);
        assertThat(patch("jefa", line, Map.of("obtained", true)).status()).isEqualTo(200);
    }

    @Test
    void anOrderWithImpossibleNumbersIsRefused() {
        assertThat(post("jefa", "/api/orders", Map.of("kind", "MEDICATION", "priority", "LOW",
                "lines", List.of(Map.of("quantity", 3)))).detail()).contains("artículo");
        long item = newItem("jefa", "MEDICATION", "Ibuprofeno 400 mg (precio)", 5, 20);
        JsonNode order = post("jefa", "/api/orders", Map.of("kind", "MEDICATION", "priority", "LOW",
                "lines", List.of(Map.of("itemId", item, "quantity", 10)))).body();
        long supplier = get("administracion", "/api/suppliers").body().valueStream()
                .filter(s -> s.get("kind").asString().equals("MEDICATION")).findFirst().orElseThrow().get("id").asLong();
        Response negative = post("administracion", "/api/orders/" + order.get("id").asLong() + "/process",
                Map.of("supplierId", supplier, "prices", List.of(Map.of(
                        "lineId", order.get("lines").get(0).get("id").asLong(), "unitPrice", -500))));
        assertThat(negative.status()).isEqualTo(422);
        assertThat(negative.detail()).contains("precio");
    }
}
