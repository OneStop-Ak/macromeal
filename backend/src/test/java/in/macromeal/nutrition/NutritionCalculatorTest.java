package in.macromeal.nutrition;

import in.macromeal.nutrition.domain.NutrientAmounts;
import in.macromeal.nutrition.domain.NutritionCalculator;
import in.macromeal.nutrition.domain.ResolvedRecipe;
import in.macromeal.nutrition.domain.ResolvedRecipe.Basis;
import in.macromeal.nutrition.domain.ResolvedRecipe.ComponentPart;
import in.macromeal.nutrition.domain.ResolvedRecipe.IngredientPart;
import in.macromeal.nutrition.domain.ResolvedRecipe.RecipeKind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static java.math.BigDecimal.valueOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Mirrors the demo recipe seeded in V4 and the reference SQL resolver in
 * docs/verify_schema.sql. The expected figures below are hand-calculated; if
 * this test and the SQL ever disagree, one implementation has drifted.
 */
class NutritionCalculatorTest {

    private final NutritionCalculator calculator = new NutritionCalculator();

    private static NutrientAmounts per100g(double kcal, double protein, double carb, double fat) {
        return new NutrientAmounts(Map.of(
                "energy_kcal", valueOf(kcal),
                "protein_g", valueOf(protein),
                "carbohydrate_g", valueOf(carb),
                "fat_g", valueOf(fat)));
    }

    /** 300 g batch: 280 g curd + 10 g olive oil. */
    private ResolvedRecipe turmericYogurtSauce() {
        return new ResolvedRecipe(1L, "turmeric-yogurt-sauce", RecipeKind.COMPONENT,
                valueOf(300), Optional.empty(),
                List.of(
                        new IngredientPart(3L, "curd-whole-milk",
                                per100g(60, 3.5, 4.0, 3.0),
                                valueOf(280), Basis.RAW, Optional.empty(), Optional.empty()),
                        new IngredientPart(4L, "olive-oil",
                                per100g(884, 0, 0, 100),
                                valueOf(10), Basis.RAW, Optional.empty(), Optional.empty())));
    }

    /** 450 g serving: 150 g raw chicken, 175 g COOKED rice, 8 g oil, 60 g of the sauce. */
    private ResolvedRecipe turmericChickenRiceBowl() {
        return new ResolvedRecipe(2L, "turmeric-chicken-rice-bowl", RecipeKind.MENU_ITEM,
                valueOf(450), Optional.of(valueOf(450)),
                List.of(
                        new IngredientPart(1L, "chicken-breast-skinless",
                                per100g(120, 22.5, 0, 2.6),
                                valueOf(150), Basis.RAW, Optional.empty(), Optional.empty()),
                        new IngredientPart(2L, "rice-white-raw",
                                per100g(345, 6.8, 78.0, 0.5),
                                valueOf(175), Basis.COOKED,
                                Optional.of("boiled"), Optional.of(valueOf(2.5))),
                        new IngredientPart(4L, "olive-oil",
                                per100g(884, 0, 0, 100),
                                valueOf(8), Basis.RAW, Optional.empty(), Optional.empty()),
                        new ComponentPart(turmericYogurtSauce(), valueOf(60))));
    }

    @Test
    @DisplayName("resolves components and cooked-basis quantities to the hand-calculated figures")
    void computesNestedRecipe() {
        var result = calculator.compute(turmericChickenRiceBowl());

        assertThat(result.perServing().get("energy_kcal")).isEqualByComparingTo("543.50");
        assertThat(result.perServing().get("protein_g")).isEqualByComparingTo("40.47");
        assertThat(result.perServing().get("carbohydrate_g")).isEqualByComparingTo("56.84");
        assertThat(result.perServing().get("fat_g")).isEqualByComparingTo("15.93");
    }

    @Test
    @DisplayName("a cooked weight is converted back through the yield factor")
    void convertsCookedBasisToRaw() {
        var rice = new IngredientPart(2L, "rice-white-raw", per100g(345, 6.8, 78.0, 0.5),
                valueOf(175), Basis.COOKED, Optional.of("boiled"), Optional.of(valueOf(2.5)));

        // 175 g cooked / 2.5 = 70 g raw. Treating it as 175 g raw would overstate
        // carbohydrate by 82 g — the single most common macro-labelling error.
        assertThat(rice.rawGrams()).isEqualByComparingTo("70");
    }

    @Test
    @DisplayName("a cooked quantity with no yield factor fails loudly rather than assuming 1.0")
    void refusesCookedQuantityWithoutYieldFactor() {
        var rice = new IngredientPart(2L, "rice-white-raw", per100g(345, 6.8, 78.0, 0.5),
                valueOf(175), Basis.COOKED, Optional.of("boiled"), Optional.empty());

        assertThatThrownBy(rice::rawGrams)
                .isInstanceOf(ResolvedRecipe.MissingYieldFactorException.class)
                .hasMessageContaining("rice-white-raw");
    }

    @Test
    @DisplayName("per-100 g is scaled off the batch yield, not the serving")
    void computesPer100g() {
        var result = calculator.compute(turmericChickenRiceBowl());
        // 543.50 kcal over a 450 g yield
        assertThat(result.per100g().get("energy_kcal")).isEqualByComparingTo("120.78");
    }

    @Test
    @DisplayName("%RDA is absent rather than invented when no reference value exists")
    void omitsRdaWhenNoReference() {
        assertThat(NutritionCalculator.percentOfRda(valueOf(40.47), null)).isEmpty();
        assertThat(NutritionCalculator.percentOfRda(valueOf(40.47), BigDecimal.ZERO)).isEmpty();
        assertThat(NutritionCalculator.percentOfRda(valueOf(40.47), valueOf(55)))
                .hasValueSatisfying(pct -> assertThat(pct).isEqualByComparingTo("74"));
    }

    @Test
    @DisplayName("the input fingerprint changes when a quantity changes")
    void fingerprintTracksInputs() {
        var original = calculator.compute(turmericChickenRiceBowl()).inputHash();

        var bowl = turmericChickenRiceBowl();
        var heavier = new ResolvedRecipe(bowl.id(), bowl.slug(), bowl.kind(), bowl.yieldG(),
                bowl.servingG(),
                List.of(new IngredientPart(1L, "chicken-breast-skinless",
                        per100g(120, 22.5, 0, 2.6),
                        valueOf(200), Basis.RAW, Optional.empty(), Optional.empty())));

        assertThat(calculator.compute(heavier).inputHash()).isNotEqualTo(original);
    }
}
