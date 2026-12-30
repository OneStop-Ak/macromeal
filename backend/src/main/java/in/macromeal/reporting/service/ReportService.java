package in.macromeal.reporting.service;

import in.macromeal.catalog.api.CatalogApi;
import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.inventory.api.InventoryApi;
import in.macromeal.nutrition.api.NutritionApi;
import in.macromeal.nutrition.api.RecipePortion;
import in.macromeal.ordering.api.OrderingApi;
import in.macromeal.subscription.api.SubscriptionApi;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class ReportService {

    private final OrderingApi ordering;
    private final SubscriptionApi subscriptions;
    private final CatalogApi catalog;
    private final InventoryApi inventory;
    private final NutritionApi nutrition;

    ReportService(OrderingApi ordering, SubscriptionApi subscriptions, CatalogApi catalog,
                  InventoryApi inventory, NutritionApi nutrition) {
        this.ordering = ordering;
        this.subscriptions = subscriptions;
        this.catalog = catalog;
        this.inventory = inventory;
        this.nutrition = nutrition;
    }

    public OrderingApi.Sales sales(LocalDate from, LocalDate to) {
        if (from.isAfter(to) || from.plusYears(1).isBefore(to)) {
            throw new BusinessRuleException("Choose a range of up to one year.");
        }
        return ordering.sales(from, to);
    }

    /** Price against ingredient cost at today's average purchase prices. */
    public List<Margin> margins() {
        return catalog.publishedItems().stream().map(i -> {
            var cost = inventory.costOf(i.contents());
            var percent = BigDecimal.valueOf(cost.paise() * 100).divide(BigDecimal.valueOf(i.pricePaise()), 1, RoundingMode.HALF_UP);
            return new Margin(i.name(), i.pricePaise(), cost.paise(), percent, cost.complete());
        }).toList();
    }

    /** Orders waiting to be cooked, plus subscription meals that have not become orders yet. */
    public PrepList prep(LocalDate date) {
        var byRecipe = Stream.concat(ordering.portionsToCook(date).stream(), subscriptions.expectedPortions(date).stream())
                .collect(Collectors.toMap(RecipePortion::recipeId, Function.identity(),
                        (a, b) -> new RecipePortion(a.recipeId(), a.name(), a.grams().add(b.grams()))));
        var names = nutrition.ingredientNames();
        var ingredients = byRecipe.values().stream()
                .flatMap(p -> nutrition.rawIngredientsFor(p.recipeId(), p.grams()).entrySet().stream())
                .collect(Collectors.groupingBy(e -> e.getKey(),
                        Collectors.reducing(BigDecimal.ZERO, e -> e.getValue(), BigDecimal::add)));
        return new PrepList(date,
                byRecipe.values().stream().map(p -> new Line(p.name(), round(p.grams()))).sorted(Comparator.comparing(Line::name)).toList(),
                ingredients.entrySet().stream().map(e -> new Line(names.get(e.getKey()), round(e.getValue())))
                        .sorted(Comparator.comparing(Line::name)).toList());
    }

    private static BigDecimal round(BigDecimal grams) { return grams.setScale(0, RoundingMode.HALF_UP); }

    public record Margin(String name, long pricePaise, long costPaise, BigDecimal costPercent, boolean complete) {}
    /** Recipes in finished grams, ingredients in raw grams. */
    public record PrepList(LocalDate date, List<Line> recipes, List<Line> ingredients) {}
    public record Line(String name, BigDecimal grams) {}
}
