package in.macromeal.nutrition.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Optional;

/**
 * A recipe loaded in full — its parts, and for every ingredient part the
 * composition and yield factor needed to value it. Built once by the loader so
 * the calculator never touches a repository and never issues an N+1 query.
 *
 * @param yieldG   finished weight of one batch
 * @param servingG what one customer receives; empty for COMPONENT recipes
 */
public record ResolvedRecipe(
        long id,
        String slug,
        RecipeKind kind,
        BigDecimal yieldG,
        Optional<BigDecimal> servingG,
        List<Part> parts
) {

    public enum RecipeKind { MENU_ITEM, COMPONENT }

    public enum Basis { RAW, COOKED }

    public sealed interface Part permits IngredientPart, ComponentPart {}

    /**
     * One ingredient in a recipe.
     *
     * <p>The {@code basis}/{@code yieldFactor} pair is the crux of the whole
     * engine. Composition is stored per 100 g raw, so a quantity written as a
     * cooked weight has to be divided back through the yield factor before it
     * can be valued. "175 g cooked rice" is 70 g of raw rice, not 175 g — get
     * this wrong and the carbohydrate figure is out by 150%.
     */
    public record IngredientPart(
            long ingredientId,
            String ingredientSlug,
            NutrientAmounts per100gRaw,
            BigDecimal quantityG,
            Basis basis,
            Optional<String> cookingMethod,
            Optional<BigDecimal> yieldFactor
    ) implements Part {

        /** Raw-weight equivalent of this part, which is what composition is keyed on. */
        public BigDecimal rawGrams() {
            if (basis == Basis.RAW) {
                return quantityG;
            }
            // A missing yield factor for a cooked quantity is a data gap, not a
            // reason to assume 1.0. Defaulting here would silently overstate
            // every cooked-basis ingredient, so it fails loudly instead.
            var factor = yieldFactor.orElseThrow(() -> new MissingYieldFactorException(
                    ingredientSlug, cookingMethod.orElse("(none)")));
            return quantityG.divide(factor, MathContext.DECIMAL64);
        }
    }

    /** Another recipe used as a component — a sauce, spice blend or cooked base. */
    public record ComponentPart(ResolvedRecipe recipe, BigDecimal quantityG) implements Part {

        /**
         * This part's share of the component's batch. Taking 60 g from a
         * 300 g batch of sauce draws 20% of everything in it.
         */
        public BigDecimal shareOfBatch() {
            return quantityG.divide(recipe.yieldG(), MathContext.DECIMAL64);
        }
    }

    public static class MissingYieldFactorException extends IllegalStateException {
        public MissingYieldFactorException(String ingredientSlug, String cookingMethod) {
            super("ingredient '%s' is used as a COOKED weight for method '%s' but has no "
                    .formatted(ingredientSlug, cookingMethod)
                    + "yield factor; add a row to ingredient_yield before computing nutrition");
        }
    }
}
