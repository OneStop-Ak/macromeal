package in.macromeal.nutrition.api;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

/** Published contract of the nutrition module. */
public interface NutritionApi {

    /** Facts for the recipes that exist and have computed nutrition; others are absent from the map. */
    Map<Long, RecipeFacts> facts(Collection<Long> recipeIds);

    /** Formats amounts for display, adding %RDA only where the reference value is confirmed. */
    NutritionCard card(Map<String, BigDecimal> amounts, boolean verified);

    /** Raw grams of each ingredient behind {@code finishedGrams} of a recipe, keyed by ingredient id. */
    Map<Long, BigDecimal> rawIngredientsFor(long recipeId, BigDecimal finishedGrams);

    Map<Long, String> ingredientNames();

    /**
     * @param publishable whether customers may see it. Normally that means VERIFIED.
     */
    record RecipeFacts(long id, String slug, String name, boolean menuItem, Tier tier, BigDecimal servingG,
                       Map<String, BigDecimal> perServing, Map<String, BigDecimal> per100g,
                       String inputHash, boolean verified, boolean publishable, NutritionCard card) {}
}
