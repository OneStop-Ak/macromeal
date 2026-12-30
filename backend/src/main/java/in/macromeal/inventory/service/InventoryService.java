package in.macromeal.inventory.service;

import in.macromeal.common.error.NotFoundException;
import in.macromeal.inventory.api.InventoryApi;
import in.macromeal.inventory.repository.StockRepository;
import in.macromeal.nutrition.api.NutritionApi;
import in.macromeal.nutrition.api.RecipePortion;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

@Service
@Transactional
public class InventoryService implements InventoryApi {

    private static final BigDecimal KG = BigDecimal.valueOf(1000);

    private final StockRepository stock;
    private final NutritionApi nutrition;
    private final Clock clock;

    InventoryService(StockRepository stock, NutritionApi nutrition, Clock clock) {
        this.stock = stock;
        this.nutrition = nutrition;
        this.clock = clock;
    }

    @Override
    public Cost consume(String reference, List<RecipePortion> portions) {
        var total = BigDecimal.ZERO;
        var complete = true;
        // Sorted by ingredient, so two orders always lock rows in the same order and cannot deadlock.
        for (var e : rawGrams(portions).entrySet()) {
            var rate = stock.lock(e.getKey()).avgCostPaisePerKg();
            var cost = cost(e.getValue(), rate);
            stock.move(e.getKey(), "CONSUMPTION", e.getValue().negate(), cost, reference, clock.instant());
            total = total.add(cost);
            complete &= rate.signum() > 0;
        }
        return new Cost(total.setScale(0, RoundingMode.HALF_UP).longValueExact(), complete);
    }

    @Override
    public void giveBack(String reference) {
        for (var m : stock.unreversed(reference)) {
            stock.lock(m.ingredientId());
            stock.move(m.ingredientId(), "REVERSAL", m.quantityG().negate(), m.costPaise().negate(), reference, clock.instant());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Cost costOf(List<RecipePortion> portions) {
        var all = stock.all();
        var total = BigDecimal.ZERO;
        var complete = true;
        for (var e : rawGrams(portions).entrySet()) {
            var s = all.get(e.getKey());
            var rate = s == null ? BigDecimal.ZERO : s.avgCostPaisePerKg();
            total = total.add(cost(e.getValue(), rate));
            complete &= rate.signum() > 0;
        }
        return new Cost(total.setScale(0, RoundingMode.HALF_UP).longValueExact(), complete);
    }

    private static BigDecimal cost(BigDecimal grams, BigDecimal paisePerKg) {
        return grams.multiply(paisePerKg).divide(KG, 4, RoundingMode.HALF_UP);
    }

    private SortedMap<Long, BigDecimal> rawGrams(List<RecipePortion> portions) {
        var out = new TreeMap<Long, BigDecimal>();
        for (var p : portions) {
            nutrition.rawIngredientsFor(p.recipeId(), p.grams()).forEach((id, g) -> out.merge(id, g, BigDecimal::add));
        }
        out.replaceAll((id, g) -> g.setScale(3, RoundingMode.HALF_UP));
        return out;
    }

    // ---------- admin ----------

    @Transactional(readOnly = true)
    public List<StockView> list() {
        var all = stock.all();
        return nutrition.ingredientNames().entrySet().stream().map(e -> {
            var s = all.getOrDefault(e.getKey(), new StockRepository.Stock(e.getKey(),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
            return new StockView(e.getKey(), e.getValue(), s.onHandG(), s.reorderLevelG(), s.avgCostPaisePerKg(),
                    s.reorderLevelG().signum() > 0 && s.onHandG().compareTo(s.reorderLevelG()) <= 0);
        }).sorted(Comparator.comparing(StockView::name)).toList();
    }

    /** Moves the weighted average cost. Stock below zero counts as none, so it cannot skew the price. */
    public void purchase(long ingredientId, BigDecimal grams, long totalPaise, String reference) {
        requireIngredient(ingredientId);
        var s = stock.lock(ingredientId);
        var held = s.onHandG().max(BigDecimal.ZERO);
        var value = held.multiply(s.avgCostPaisePerKg()).divide(KG, MathContext.DECIMAL64).add(BigDecimal.valueOf(totalPaise));
        stock.setAverageCost(ingredientId, value.multiply(KG).divide(held.add(grams), 4, RoundingMode.HALF_UP));
        stock.move(ingredientId, "PURCHASE", grams, BigDecimal.valueOf(totalPaise), reference, clock.instant());
    }

    public void waste(long ingredientId, BigDecimal grams, String reason) {
        requireIngredient(ingredientId);
        var s = stock.lock(ingredientId);
        stock.move(ingredientId, "WASTAGE", grams.negate(), cost(grams, s.avgCostPaisePerKg()), reason, clock.instant());
    }

    /** Records a physical count; the difference becomes an adjustment. */
    public void count(long ingredientId, BigDecimal countedGrams, BigDecimal reorderLevelG) {
        requireIngredient(ingredientId);
        var difference = countedGrams.subtract(stock.lock(ingredientId).onHandG());
        if (difference.signum() != 0) {
            stock.move(ingredientId, "ADJUSTMENT", difference, BigDecimal.ZERO, "stock count", clock.instant());
        }
        stock.setReorderLevel(ingredientId, reorderLevelG);
    }

    private void requireIngredient(long id) {
        if (!nutrition.ingredientNames().containsKey(id)) throw new NotFoundException("ingredient", id);
    }

    public record StockView(long ingredientId, String name, BigDecimal onHandG, BigDecimal reorderLevelG,
                            BigDecimal avgCostPaisePerKg, boolean low) {}
}
