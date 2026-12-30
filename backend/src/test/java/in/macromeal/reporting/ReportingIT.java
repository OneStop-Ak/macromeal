package in.macromeal.reporting;

import com.fasterxml.jackson.databind.JsonNode;
import in.macromeal.identity.api.Role;
import in.macromeal.support.Kitchen;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReportingIT extends Kitchen {

    private static JsonNode named(JsonNode list, String name) {
        for (var n : list) if (n.get("name").asText().equals(name)) return n;
        throw new AssertionError(name + " missing from " + list);
    }

    @Test
    void aPaidOrderShowsUpInSalesMarginsAndPrep() {
        var dish = publish(20000);
        post("/api/admin/inventory/" + dish.ingredientId() + "/purchases", dish.admin(), Map.of("grams", 1000, "totalPaise", 40000));
        var user = user(Role.CUSTOMER);
        var placed = post("/api/orders", user, Map.of("idempotencyKey", UUID.randomUUID().toString(), "type", "DINE_IN",
                "lines", List.of(Map.of("menuItemId", menuItemId(dish), "quantity", 3))));
        post("/api/payments/" + placed.at("/checkout/paymentId").asLong() + "/simulate", user, null);

        var today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        var sales = get("/api/admin/reports/sales?from=" + today + "&to=" + today, dish.admin());
        assertThat(named(sales.get("items"), dish.slug()).get("revenuePaise").asLong()).isEqualTo(60000);
        assertThat(sales.at("/days/0/cogsPaise").asLong()).isGreaterThanOrEqualTo(12000);

        var margin = named(get("/api/admin/reports/margins", dish.admin()), dish.slug());
        assertThat(margin.get("costPaise").asLong()).isEqualTo(4000);
        assertThat(margin.get("costPercent").asDouble()).isEqualTo(20);

        var prep = get("/api/kitchen/prep?date=" + today, user(Role.STAFF));
        assertThat(named(prep.get("recipes"), dish.slug()).get("grams").asInt()).isEqualTo(600);
        assertThat(named(prep.get("ingredients"), dish.slug() + "-ing").get("grams").asInt()).isEqualTo(300);
        call(HttpMethod.GET, "/api/admin/reports/margins", user, null, 403);
    }

    @Test
    void theGoalCalculatorIsOffUntilSignedOff() {
        call(HttpMethod.POST, "/api/goals/estimate", null, Map.of("sex", "MALE", "age", 30, "heightCm", 180,
                "weightKg", 80, "activity", "MODERATE", "goal", "MAINTAIN"), 404);
    }
}
