package in.macromeal.nutrition.domain;

import in.macromeal.nutrition.domain.ResolvedRecipe.ComponentPart;
import in.macromeal.nutrition.domain.ResolvedRecipe.IngredientPart;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The nutrition engine. Pure domain logic — no Spring, no JPA, no clock.
 *
 * <h2>The model</h2>
 * Cooking moves water, not nutrients. The protein in a batch of food equals the
 * protein that went into it, however much the batch weighs when it comes off
 * the heat. So:
 *
 * <pre>
 *   batch nutrients   = Σ over ingredient parts  ( composition_per_100g_raw × raw_grams / 100 )
 *                     + Σ over component parts   ( component_batch_nutrients × quantity / component_yield )
 *
 *   per serving       = batch nutrients × serving_g / yield_g
 *   per 100 g         = batch nutrients × 100       / yield_g
 * </pre>
 *
 * <p>There is a second, independent implementation of this as a recursive CTE
 * in {@code docs/verify_schema.sql}. Keep them in agreement — if the Java and
 * the SQL ever disagree on the demo recipe, one of them has a bug.
 */
public final class NutritionCalculator {

    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** Guards against a cycle the database trigger somehow let through. */
    private static final int MAX_DEPTH = 10;

    /** Scale for stored and displayed figures. */
    private static final int OUTPUT_SCALE = 2;

    public ComputedNutrition compute(ResolvedRecipe recipe) {
        var batch = batchTotals(recipe, 0);

        var perServing = recipe.servingG()
                .map(serving -> batch.scaledBy(serving.divide(recipe.yieldG(), MC)))
                .orElse(batch);

        var per100g = batch.scaledBy(HUNDRED.divide(recipe.yieldG(), MC));

        return new ComputedNutrition(
                recipe.id(),
                perServing.rounded(OUTPUT_SCALE),
                per100g.rounded(OUTPUT_SCALE),
                inputFingerprint(recipe)
        );
    }

    /** Nutrient content of one whole batch, i.e. of {@code recipe.yieldG()} grams. */
    private NutrientAmounts batchTotals(ResolvedRecipe recipe, int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalStateException(
                    "component nesting deeper than " + MAX_DEPTH + " starting at recipe "
                            + recipe.slug() + "; check recipe_item for a cycle the trigger missed");
        }

        var total = NutrientAmounts.EMPTY;

        for (var part : recipe.parts()) {
            total = total.plus(switch (part) {

                case IngredientPart ingredient ->
                        ingredient.per100gRaw()
                                  .scaledBy(ingredient.rawGrams().divide(HUNDRED, MC));

                case ComponentPart component ->
                        batchTotals(component.recipe(), depth + 1)
                                .scaledBy(component.shareOfBatch());
            });
        }

        return total;
    }

    /**
     * Fingerprint of everything the result depends on. Stored alongside the
     * cached figures so staleness can be detected without recomputing: if the
     * fingerprint of the current inputs differs from the stored one, the cache
     * is out of date.
     */
    private String inputFingerprint(ResolvedRecipe recipe) {
        var sb = new StringBuilder();
        appendFingerprint(recipe, sb, 0);
        try {
            // Orders keep this as the recipe version the customer saw, so a
            // 32-bit hash with its easy collisions is not enough.
            var digest = MessageDigest.getInstance("SHA-256")
                    .digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void appendFingerprint(ResolvedRecipe recipe, StringBuilder sb, int depth) {
        if (depth > MAX_DEPTH) return;
        sb.append('r').append(recipe.id()).append(':').append(recipe.yieldG())
          .append('/').append(recipe.servingG().map(BigDecimal::toPlainString).orElse("-"));
        for (var part : recipe.parts()) {
            switch (part) {
                case IngredientPart i -> sb.append("|i")
                        .append(i.ingredientId()).append('=').append(i.rawGrams())
                        .append('@').append(new TreeMap<>(i.per100gRaw().byCode()));
                case ComponentPart c -> {
                    sb.append("|c").append(c.quantityG());
                    appendFingerprint(c.recipe(), sb, depth + 1);
                }
            }
        }
    }

    /**
     * Percentage of a reference allowance, for display on the nutrition card.
     *
     * @return empty when no reference value exists for that nutrient — the card
     *         must then print the amount with no percentage rather than invent one.
     */
    public static Optional<BigDecimal> percentOfRda(BigDecimal amount, BigDecimal rdaAmount) {
        if (rdaAmount == null || rdaAmount.signum() <= 0) {
            return Optional.empty();
        }
        return Optional.of(amount.multiply(HUNDRED, MC)
                                 .divide(rdaAmount, 0, RoundingMode.HALF_UP));
    }

    public record ComputedNutrition(
            long recipeId,
            NutrientAmounts perServing,
            NutrientAmounts per100g,
            String inputHash
    ) {
        public Map<String, BigDecimal> perServingByCode() { return perServing.byCode(); }
    }
}
