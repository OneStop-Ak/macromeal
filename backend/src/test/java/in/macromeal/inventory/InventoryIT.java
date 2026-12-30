package in.macromeal.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import in.macromeal.inventory.api.InventoryApi;
import in.macromeal.nutrition.api.RecipePortion;
import in.macromeal.support.Kitchen;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class InventoryIT extends Kitchen {

    @Autowired InventoryApi inventory;

    private JsonNode stock(Dish d) {
        for (var s : get("/api/admin/inventory", d.admin())) {
            if (s.get("ingredientId").asLong() == d.ingredientId()) return s;
        }
        throw new AssertionError("no stock row");
    }

    @Test
    void purchasesAverageTheCostAndConsumptionIsReversedOnce() {
        var dish = verifiedRecipe(true);
        var path = "/api/admin/inventory/" + dish.ingredientId();
        post(path + "/purchases", dish.admin(), Map.of("grams", 1000, "totalPaise", 10000));
        post(path + "/purchases", dish.admin(), Map.of("grams", 1000, "totalPaise", 30000));
        assertThat(stock(dish).get("avgCostPaisePerKg").asDouble()).isEqualTo(20000);

        // 400 g finished = 200 g raw = 40 rupees at 200 rupees a kilo
        var portions = List.of(new RecipePortion(dish.recipeId(), "x", BigDecimal.valueOf(400)));
        var cost = inventory.consume("test:" + dish.slug(), portions);
        assertThat(cost).isEqualTo(new InventoryApi.Cost(4000, true));
        assertThat(stock(dish).get("onHandG").asDouble()).isEqualTo(1800);

        inventory.giveBack("test:" + dish.slug());
        inventory.giveBack("test:" + dish.slug());
        assertThat(stock(dish).get("onHandG").asDouble()).isEqualTo(2000);
    }

    @Test
    void aCountAdjustsStockAndFlagsLowLevels() {
        var dish = verifiedRecipe(true);
        put("/api/admin/inventory/" + dish.ingredientId() + "/count", dish.admin(), Map.of("grams", 300, "reorderLevelG", 500));
        assertThat(stock(dish).get("low").asBoolean()).isTrue();
        assertThat(inventory.costOf(List.of(new RecipePortion(dish.recipeId(), "x", BigDecimal.TEN))).complete()).isFalse();
    }
}
