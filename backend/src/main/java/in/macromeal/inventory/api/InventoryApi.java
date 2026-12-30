package in.macromeal.inventory.api;

import in.macromeal.nutrition.api.RecipePortion;

import java.util.List;

public interface InventoryApi {

    /** Takes the raw ingredients out of stock, inside the caller's transaction. */
    Cost consume(String reference, List<RecipePortion> portions);

    /** Puts back what {@code reference} consumed. Safe to repeat. */
    void giveBack(String reference);

    /** Ingredient cost at current average prices, without touching stock. */
    Cost costOf(List<RecipePortion> portions);

    /** @param complete false when an ingredient has no purchase price yet, so the cost is understated */
    record Cost(long paise, boolean complete) {}
}
