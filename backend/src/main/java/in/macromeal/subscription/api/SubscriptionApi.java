package in.macromeal.subscription.api;

import in.macromeal.nutrition.api.RecipePortion;

import java.time.LocalDate;
import java.util.List;

public interface SubscriptionApi {

    /** Meals due that day that have not become orders yet, so prep can be planned ahead. */
    List<RecipePortion> expectedPortions(LocalDate date);
}
