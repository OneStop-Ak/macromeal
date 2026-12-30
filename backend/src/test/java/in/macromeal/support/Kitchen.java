package in.macromeal.support;

import com.fasterxml.jackson.databind.JsonNode;
import in.macromeal.identity.api.Role;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Adds verified test recipes through the public API, the way staff would. */
public abstract class Kitchen extends IntegrationTest {

    protected static final String ADMIN = "/api/admin/nutrition";

    protected JsonNode ingredient(long admin, String slug, String source, double kcal, double protein) {
        return put(ADMIN + "/ingredients/" + slug, admin, Map.of("name", slug, "source", source, "sourceRef", "TEST-1",
                "nutrients", Map.of("energy_kcal", kcal, "protein_g", protein, "carbohydrate_g", 10, "fat_g", 1),
                "yields", Map.of("boiled", 2.5)));
    }

    protected Map<String, Object> recipeBody(String slug, boolean menuItem, double yieldG, List<Map<String, Object>> items) {
        var body = new HashMap<String, Object>(Map.of("slug", slug, "name", slug, "menuItem", menuItem,
                "yieldG", yieldG, "items", items));
        if (menuItem) body.putAll(Map.of("tier", "BUILD", "servingG", yieldG));
        return body;
    }

    protected long verify(long admin, long recipeId) {
        for (var rda : get(ADMIN + "/reference", admin).get("rda")) {
            if (rda.get("source").asText().equals("PLACEHOLDER_VERIFY")) {
                put(ADMIN + "/rda/" + rda.get("nutrientCode").asText(), admin,
                        Map.of("amount", rda.get("amount"), "source", "TEST_SOURCE"));
            }
        }
        post(ADMIN + "/recipes/" + recipeId + "/submit", admin, null);
        post(ADMIN + "/recipes/" + recipeId + "/verify", user(Role.NUTRITIONIST), null);
        return recipeId;
    }

    /** A verified recipe of 100 g raw of one new ingredient per 200 g finished. */
    protected Dish verifiedRecipe(boolean menuItem) {
        var admin = user(Role.ADMIN);
        var slug = "dish-" + next();
        var ingredientId = ingredient(admin, slug + "-ing", "IFCT_2017", 200, 20).get("id").asLong();
        var id = post(ADMIN + "/recipes", admin, recipeBody(slug, menuItem, 200,
                List.of(Map.of("ingredientId", ingredientId, "quantityG", 100)))).get("id").asLong();
        return new Dish(verify(admin, id), slug, ingredientId, admin);
    }

    /** On the public menu: one 200 g serving, made from 100 g raw. */
    protected Dish publish(long pricePaise) {
        var dish = verifiedRecipe(true);
        put("/api/admin/menu/" + dish.recipeId(), dish.admin(), Map.of("pricePaise", pricePaise,
                "veg", true, "available", true, "published", true, "sortOrder", 1));
        return dish;
    }

    protected long menuItemId(Dish dish) {
        return get("/api/menu/" + dish.slug(), null).get("id").asLong();
    }

    /** A 100 g bowl option at 100 kcal per portion. */
    protected long option(String group, long pricePaise) {
        var dish = verifiedRecipe(false);
        put("/api/admin/flex/" + dish.recipeId(), dish.admin(), Map.of("group", group, "portionG", 100,
                "pricePaise", pricePaise, "maxPortions", 2, "veg", true, "available", true));
        for (var o : get("/api/flex/options", null)) {
            if (o.get("recipeId").asLong() == dish.recipeId()) return o.get("id").asLong();
        }
        throw new AssertionError("option missing");
    }

    protected record Dish(long recipeId, String slug, long ingredientId, long admin) {}
}
