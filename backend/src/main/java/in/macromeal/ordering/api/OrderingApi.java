package in.macromeal.ordering.api;

import in.macromeal.catalog.api.CatalogApi.Selection;
import in.macromeal.nutrition.api.RecipePortion;

import java.time.LocalDate;
import java.util.List;

public interface OrderingApi {

    /** GST-inclusive price of {@code quantity} units today. */
    long quoteTotal(Selection selection, int quantity);

    /**
     * Places and confirms an order the caller has already been paid for, inside
     * the caller's transaction.
     */
    Placed placePrepaid(long userId, String idempotencyKey, Selection selection, int quantity,
                        OrderType type, String address, LocalDate serviceDate);

    /** Everything confirmed but not yet cooked for a day. */
    List<RecipePortion> portionsToCook(LocalDate serviceDate);

    Sales sales(LocalDate from, LocalDate to);

    record Placed(long orderId, long totalPaise) {}

    /** Published in the cancelling transaction for prepaid orders, so the payer can give the money back. */
    record PrepaidOrderCancelled(long orderId, long userId, long totalPaise) {}

    /** Revenue excludes GST. {@code cogsComplete} is false when any cost was missing. */
    record Sales(List<Day> days, List<Item> items) {}
    record Day(LocalDate date, long orders, long revenuePaise, long cogsPaise, boolean cogsComplete) {}
    record Item(String name, long quantity, long revenuePaise) {}
}
