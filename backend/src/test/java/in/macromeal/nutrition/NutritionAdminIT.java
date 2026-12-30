package in.macromeal.nutrition;

import in.macromeal.identity.api.Role;
import in.macromeal.support.Kitchen;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NutritionAdminIT extends Kitchen {

    @Test
    void seededDemoBowlMatchesTheHandCalculatedFigures() {
        var admin = user(Role.ADMIN);
        for (var r : get(ADMIN + "/recipes", admin)) {
            if (r.get("slug").asText().equals("turmeric-chicken-rice-bowl")) {
                assertThat(r.at("/perServing/energy_kcal").asDouble()).isEqualTo(543.50);
                assertThat(r.at("/perServing/protein_g").asDouble()).isEqualTo(40.47);
                assertThat(r.at("/perServing/carbohydrate_g").asDouble()).isEqualTo(56.84);
                assertThat(r.at("/perServing/fat_g").asDouble()).isEqualTo(15.93);
                return;
            }
        }
        throw new AssertionError("demo bowl missing");
    }

    @Test
    void changingAnIngredientRecomputesNestedRecipesAndWithdrawsTheirSignOff() {
        var sauce = verifiedRecipe(false);
        var bowl = post(ADMIN + "/recipes", sauce.admin(), recipeBody("bowl-" + next(), true, 400,
                List.of(Map.of("componentRecipeId", sauce.recipeId(), "quantityG", 100)))).get("id").asLong();
        verify(sauce.admin(), bowl);
        var before = get(ADMIN + "/recipes/" + bowl, sauce.admin());
        assertThat(before.at("/perServing/energy_kcal").asDouble()).isEqualTo(100);

        ingredient(sauce.admin(), sauce.slug() + "-ing", "IFCT_2017", 300, 20);

        var after = get(ADMIN + "/recipes/" + bowl, sauce.admin());
        assertThat(after.at("/perServing/energy_kcal").asDouble()).isEqualTo(150);
        assertThat(after.get("status").asText()).isEqualTo("PENDING_REVIEW");
        assertThat(after.get("verifiedBy").isNull()).isTrue();
    }

    @Test
    void estimatesBlockVerificationAndAdminsCannotSignOff() {
        var admin = user(Role.ADMIN);
        var slug = "est-" + next();
        var ing = ingredient(admin, slug, "ESTIMATE", 100, 10).get("id").asLong();
        var id = post(ADMIN + "/recipes", admin, recipeBody(slug, true, 100,
                List.of(Map.of("ingredientId", ing, "quantityG", 50)))).get("id").asLong();
        post(ADMIN + "/recipes/" + id + "/submit", admin, null);
        call(HttpMethod.POST, ADMIN + "/recipes/" + id + "/verify", admin, null, 422);
        var refusal = call(HttpMethod.POST, ADMIN + "/recipes/" + id + "/verify", user(Role.NUTRITIONIST), null, 422);
        assertThat(refusal.get("detail").asText()).contains("still an estimate");
    }

    @Test
    void loopsAndCookedWeightsWithoutAYieldAreRefused() {
        var sauce = verifiedRecipe(false);
        var outer = post(ADMIN + "/recipes", sauce.admin(), recipeBody("outer-" + next(), false, 100,
                List.of(Map.of("componentRecipeId", sauce.recipeId(), "quantityG", 10)))).get("id").asLong();
        call(HttpMethod.PUT, ADMIN + "/recipes/" + sauce.recipeId(), sauce.admin(), recipeBody(sauce.slug(), false, 100,
                List.of(Map.of("componentRecipeId", outer, "quantityG", 10))), 422);
        call(HttpMethod.POST, ADMIN + "/recipes", sauce.admin(), recipeBody("noyield-" + next(), false, 100,
                List.of(Map.of("ingredientId", sauce.ingredientId(), "quantityG", 10,
                        "cooked", true, "cookingMethod", "grilled"))), 422);
    }

    @Test
    void csvImportIsAllOrNothing() {
        var admin = user(Role.ADMIN);
        var a = "csv-" + next();
        var header = "slug,name,source,source_ref,energy_kcal,protein_g,carbohydrate_g,fat_g,yield:boiled\n";
        var good = a + ",\"Dal, toor\",IFCT_2017,B021,330,21,55,1.5,2.4\n";
        call(HttpMethod.POST, ADMIN + "/ingredients/import", admin, Map.of("csv", header + good + "bad,Bad,IFCT_2017,X,abc,1,1,1,\n"), 422);
        assertThat(get(ADMIN + "/ingredients", admin).findValuesAsText("slug")).doesNotContain(a);
        assertThat(post(ADMIN + "/ingredients/import", admin, Map.of("csv", header + good)).get("imported").asInt()).isEqualTo(1);
        assertThat(get(ADMIN + "/ingredients", admin).findValuesAsText("name")).contains("Dal, toor");
    }
}
