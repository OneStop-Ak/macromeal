package in.macromeal.catalog.service;

import in.macromeal.catalog.api.CatalogApi;
import in.macromeal.catalog.api.FlexGroup;
import in.macromeal.catalog.repository.FlexOption;
import in.macromeal.catalog.repository.FlexOptionRepository;
import in.macromeal.catalog.repository.MenuItem;
import in.macromeal.catalog.repository.MenuItemRepository;
import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.common.error.NotFoundException;
import in.macromeal.nutrition.api.NutritionApi;
import in.macromeal.nutrition.api.NutritionApi.RecipeFacts;
import in.macromeal.nutrition.api.NutritionCard;
import in.macromeal.nutrition.api.RecipePortion;
import in.macromeal.nutrition.api.Tier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class CatalogService implements CatalogApi {

    private final MenuItemRepository items;
    private final FlexOptionRepository options;
    private final NutritionApi nutrition;

    CatalogService(MenuItemRepository items, FlexOptionRepository options, NutritionApi nutrition) {
        this.items = items;
        this.options = options;
        this.nutrition = nutrition;
    }

    // ---------- public menu ----------

    /** Items whose recipe has lost its sign-off drop off here without anyone unpublishing them. */
    @Transactional(readOnly = true)
    public List<Dish> menu(Tier tier) {
        return dishes().stream().filter(d -> d.published() && d.publishable())
                .filter(d -> tier == null || d.tier() == tier).toList();
    }

    @Transactional(readOnly = true)
    public Dish dish(String slug) {
        return menu(null).stream().filter(d -> d.slug().equals(slug)).findFirst()
                .orElseThrow(() -> new NotFoundException("dish", slug));
    }

    // ---------- build your own bowl ----------

    @Transactional(readOnly = true)
    public List<Option> flexMenu() {
        return allOptions().stream().filter(o -> o.available() && o.publishable()).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PricedItem price(Selection s) {
        var hasPicks = s.picks() != null && !s.picks().isEmpty();
        if ((s.menuItemId() != null) == hasPicks) {
            throw new BusinessRuleException("Choose either a dish or bowl ingredients.");
        }
        return hasPicks ? priceBowl(s.picks()) : priceDish(s.menuItemId());
    }

    private PricedItem priceDish(long menuItemId) {
        var item = items.findById(menuItemId).orElseThrow(() -> new NotFoundException("menu item", menuItemId));
        var facts = nutrition.facts(List.of(item.getRecipeId())).get(item.getRecipeId());
        if (facts == null || !facts.publishable() || !item.isPublished()) {
            throw new BusinessRuleException("That dish is not on the menu.");
        }
        if (!item.isAvailable()) {
            throw new BusinessRuleException(facts.name() + " is sold out.");
        }
        return priced(item, facts);
    }

    private static PricedItem priced(MenuItem item, RecipeFacts facts) {
        return new PricedItem(facts.name(), item.getPricePaise(), facts.card(), facts.inputHash(),
                List.of(new RecipePortion(facts.id(), facts.name(), facts.servingG())));
    }

    private PricedItem priceBowl(List<Pick> picks) {
        var chosen = options.findAllById(picks.stream().map(Pick::optionId).toList()).stream()
                .collect(Collectors.toMap(FlexOption::getId, Function.identity()));
        var facts = nutrition.facts(chosen.values().stream().map(FlexOption::getRecipeId).toList());

        long price = 0;
        var verified = true;
        var totals = new HashMap<String, BigDecimal>();
        var contents = new ArrayList<RecipePortion>();
        var hashes = new ArrayList<String>();
        var groups = new HashSet<FlexGroup>();
        var seen = new HashSet<Long>();
        for (var pick : picks) {
            var option = chosen.get(pick.optionId());
            var f = option == null ? null : facts.get(option.getRecipeId());
            if (f == null || !f.publishable() || !option.isAvailable()) {
                throw new BusinessRuleException("One of those ingredients is not available.");
            }
            if (!seen.add(option.getId()) || pick.portions() < 1 || pick.portions() > option.getMaxPortions()) {
                throw new BusinessRuleException("%s: choose 1 to %d portions.".formatted(f.name(), option.getMaxPortions()));
            }
            var portion = new RecipePortion(f.id(), f.name(), option.getPortionG()).times(pick.portions());
            scale(f.per100g(), portion.grams()).forEach((k, v) -> totals.merge(k, v, BigDecimal::add));
            price += option.getPricePaise() * pick.portions();
            verified &= f.verified();
            contents.add(portion);
            hashes.add(f.inputHash());
            groups.add(option.getFlexGroup());
        }
        if (!groups.contains(FlexGroup.BASE) || !groups.contains(FlexGroup.PROTEIN)) {
            throw new BusinessRuleException("A bowl needs at least one base and one protein.");
        }
        if (price <= 0) {
            throw new BusinessRuleException("That bowl has no price yet.");
        }
        return new PricedItem("Build-your-own bowl", price, nutrition.card(totals, verified),
                String.join("+", hashes), contents);
    }

    private static Map<String, BigDecimal> scale(Map<String, BigDecimal> per100g, BigDecimal grams) {
        var out = new HashMap<String, BigDecimal>();
        per100g.forEach((k, v) -> out.put(k, v.multiply(grams).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)));
        return out;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PricedItem> publishedItems() {
        var published = items.findAllByOrderBySortOrderAscIdAsc().stream().filter(MenuItem::isPublished).toList();
        var facts = nutrition.facts(published.stream().map(MenuItem::getRecipeId).toList());
        return published.stream().filter(i -> facts.containsKey(i.getRecipeId()))
                .map(i -> priced(i, facts.get(i.getRecipeId()))).toList();
    }

    // ---------- admin ----------

    /** Every menu item, with whether customers can actually see it. */
    @Transactional(readOnly = true)
    public List<Dish> dishes() {
        var all = items.findAllByOrderBySortOrderAscIdAsc();
        var facts = facts(all.stream().map(MenuItem::getRecipeId).toList());
        return all.stream().filter(i -> facts.containsKey(i.getRecipeId())).map(i -> {
            var f = facts.get(i.getRecipeId());
            return new Dish(i.getId(), f.id(), f.slug(), f.name(), i.getDescription(), f.tier(), i.isVeg(),
                    i.getPricePaise(), f.servingG(), i.isAvailable(), i.isPublished(), f.publishable(),
                    i.getSortOrder(), f.card());
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<Option> allOptions() {
        var all = options.findAll();
        var facts = facts(all.stream().map(FlexOption::getRecipeId).toList());
        return all.stream().filter(o -> facts.containsKey(o.getRecipeId())).map(o -> {
            var f = facts.get(o.getRecipeId());
            return new Option(o.getId(), f.id(), f.name(), o.getFlexGroup(), o.getPortionG(), o.getPricePaise(),
                    o.getMaxPortions(), o.isVeg(), o.isAvailable(), f.publishable(), scale(f.per100g(), o.getPortionG()));
        }).sorted(Comparator.comparing(Option::group).thenComparing(Option::name)).toList();
    }

    public void saveDish(long recipeId, DishInput in) {
        if (!recipe(recipeId).menuItem()) {
            throw new BusinessRuleException("Only a menu-item recipe can go on the menu.");
        }
        if (in.published() && !recipe(recipeId).publishable()) {
            throw new BusinessRuleException("A nutritionist must verify this recipe before it is published.");
        }
        var item = items.findByRecipeId(recipeId).orElseGet(() -> new MenuItem(recipeId));
        item.update(in.description(), in.pricePaise(), in.veg(), in.available(), in.published(), in.sortOrder());
        items.save(item);
    }

    public void saveOption(long recipeId, OptionInput in) {
        if (recipe(recipeId).menuItem()) {
            throw new BusinessRuleException("Only a component recipe can be a bowl option.");
        }
        var option = options.findByRecipeId(recipeId).orElseGet(() -> new FlexOption(recipeId));
        option.update(in.group(), in.portionG(), in.pricePaise(), in.maxPortions(), in.veg(), in.available());
        options.save(option);
    }

    private RecipeFacts recipe(long id) {
        var f = nutrition.facts(List.of(id)).get(id);
        if (f == null) throw new NotFoundException("recipe", id);
        return f;
    }

    private Map<Long, RecipeFacts> facts(Collection<Long> ids) {
        return ids.isEmpty() ? Map.of() : nutrition.facts(ids);
    }

    /** @param publishable whether the recipe's sign-off lets customers see it */
    public record Dish(long id, long recipeId, String slug, String name, String description, Tier tier, boolean veg,
                       long pricePaise, BigDecimal servingG, boolean available, boolean published,
                       boolean publishable, int sortOrder, NutritionCard nutrition) {}
    public record DishInput(String description, long pricePaise, boolean veg, boolean available,
                            boolean published, int sortOrder) {}
    public record Option(long id, long recipeId, String name, FlexGroup group, BigDecimal portionG,
                         long pricePaise, int maxPortions, boolean veg, boolean available, boolean publishable,
                         Map<String, BigDecimal> perPortion) {}
    public record OptionInput(FlexGroup group, BigDecimal portionG, long pricePaise, int maxPortions,
                              boolean veg, boolean available) {}
}
