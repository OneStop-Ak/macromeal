package in.macromeal.nutrition.api;

import java.math.BigDecimal;

/** Some finished grams of a recipe: the unit that stock, cost and prep lists work in. */
public record RecipePortion(long recipeId, String name, BigDecimal grams) {
    public RecipePortion times(int quantity) {
        return new RecipePortion(recipeId, name, grams.multiply(BigDecimal.valueOf(quantity)));
    }
}
