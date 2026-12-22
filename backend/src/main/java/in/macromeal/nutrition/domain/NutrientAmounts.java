package in.macromeal.nutrition.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An immutable bag of nutrient amounts keyed by {@code nutrient.code}.
 *
 * <p>Deliberately dumb: it knows nothing about recipes, servings or RDA. All it
 * does is add and scale, which is the entire arithmetic of nutrition
 * calculation. Keeping it a value object means the calculator can be unit
 * tested without a database.
 *
 * <p>{@link BigDecimal} rather than double throughout. Macro figures end up on
 * a printed card that a customer may hold you to, and binary floating point
 * accumulates visible error across a few dozen additions.
 */
public record NutrientAmounts(Map<String, BigDecimal> byCode) {

    /** Intermediate precision. Results are rounded once, at the edge, by {@link #rounded(int)}. */
    private static final MathContext MC = MathContext.DECIMAL64;

    public static final NutrientAmounts EMPTY = new NutrientAmounts(Map.of());

    public NutrientAmounts {
        byCode = Collections.unmodifiableMap(new LinkedHashMap<>(byCode));
    }

    public BigDecimal get(String nutrientCode) {
        return byCode.getOrDefault(nutrientCode, BigDecimal.ZERO);
    }

    public NutrientAmounts plus(NutrientAmounts other) {
        if (other.byCode.isEmpty()) return this;
        if (this.byCode.isEmpty()) return other;

        var merged = new LinkedHashMap<>(this.byCode);
        other.byCode.forEach((code, amount) ->
                merged.merge(code, amount, (a, b) -> a.add(b, MC)));
        return new NutrientAmounts(merged);
    }

    public NutrientAmounts scaledBy(BigDecimal factor) {
        if (byCode.isEmpty() || BigDecimal.ONE.compareTo(factor) == 0) return this;

        var scaled = new LinkedHashMap<String, BigDecimal>(byCode.size());
        byCode.forEach((code, amount) -> scaled.put(code, amount.multiply(factor, MC)));
        return new NutrientAmounts(scaled);
    }

    /** Round every amount for storage or display. */
    public NutrientAmounts rounded(int scale) {
        var out = new LinkedHashMap<String, BigDecimal>(byCode.size());
        byCode.forEach((code, amount) -> out.put(code, amount.setScale(scale, RoundingMode.HALF_UP)));
        return new NutrientAmounts(out);
    }
}
