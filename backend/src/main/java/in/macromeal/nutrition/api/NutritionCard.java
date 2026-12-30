package in.macromeal.nutrition.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * What a customer is shown.
 *
 * @param verified   false when no nutritionist has signed the figures off
 * @param rdaBasis   reference profile behind every percentage; null when no percentage is shown
 */
public record NutritionCard(List<Line> lines, boolean verified, String rdaProfileCode,
                            String rdaBasis, String disclosure) {

    /** @param percentRda null when there is no confirmed reference value: never invent one */
    public record Line(String code, String name, String unit, BigDecimal amount, BigDecimal percentRda) {}
}
