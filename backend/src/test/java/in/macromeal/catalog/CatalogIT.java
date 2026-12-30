package in.macromeal.catalog;

import in.macromeal.support.Kitchen;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogIT extends Kitchen {

    @Test
    void aVerifiedDishIsPublicAndDisappearsWhenItsFiguresChange() {
        var dish = publish(29900);
        var shown = get("/api/menu/" + dish.slug(), null);
        assertThat(shown.at("/nutrition/verified").asBoolean()).isTrue();
        assertThat(shown.at("/nutrition/rdaBasis").asText()).isEqualTo("Adult man, moderate activity");
        assertThat(shown.at("/nutrition/lines/0/percentRda").asInt()).isEqualTo(8);   // 200 of 2500 kcal
        assertThat(get("/api/menu?tier=CUT", null).findValuesAsText("slug")).doesNotContain(dish.slug());

        ingredient(dish.admin(), dish.slug() + "-ing", "IFCT_2017", 250, 20);
        call(HttpMethod.GET, "/api/menu/" + dish.slug(), null, null, 404);
    }

    @Test
    void anUnverifiedDishCannotBePublished() {
        var dish = verifiedRecipe(true);
        put(ADMIN + "/recipes/" + dish.recipeId(), dish.admin(), recipeBody(dish.slug(), true, 100,
                List.of(Map.of("ingredientId", dish.ingredientId(), "quantityG", 100))));
        call(HttpMethod.PUT, "/api/admin/menu/" + dish.recipeId(), dish.admin(), Map.of("pricePaise", 100, "published", true), 422);
    }

    @Test
    void bowlQuoteAddsUpAndEnforcesItsRules() {
        var base = option("BASE", 5000);
        var protein = option("PROTEIN", 12000);
        var quote = post("/api/flex/quote", null, Map.of("picks", List.of(
                Map.of("optionId", base, "portions", 1), Map.of("optionId", protein, "portions", 2))));
        assertThat(quote.get("pricePaise").asLong()).isEqualTo(29000);
        assertThat(quote.at("/card/lines/0/amount").asDouble()).isEqualTo(300);       // 3 x 100 g at 100 kcal

        call(HttpMethod.POST, "/api/flex/quote", null, Map.of("picks", List.of(Map.of("optionId", base, "portions", 1))), 422);
        call(HttpMethod.POST, "/api/flex/quote", null, Map.of("picks", List.of(
                Map.of("optionId", base, "portions", 1), Map.of("optionId", protein, "portions", 9))), 422);
    }
}
