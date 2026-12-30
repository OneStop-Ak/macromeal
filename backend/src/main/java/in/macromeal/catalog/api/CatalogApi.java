package in.macromeal.catalog.api;

import in.macromeal.nutrition.api.NutritionCard;
import in.macromeal.nutrition.api.RecipePortion;

import java.util.List;

public interface CatalogApi {

    /** Prices one unit at today's price. Refuses anything unpublished, unverified or sold out. */
    PricedItem price(Selection selection);

    /** Published menu items with their price and contents, for margin reports. */
    List<PricedItem> publishedItems();

    /** Either a menu item or a set of bowl picks, never both. */
    record Selection(Long menuItemId, List<Pick> picks) {}

    record Pick(long optionId, int portions) {}

    /**
     * One unit, as sold.
     *
     * @param versionHash fingerprint of the recipe version behind the figures
     */
    record PricedItem(String name, long pricePaise, NutritionCard card, String versionHash,
                      List<RecipePortion> contents) {}
}
