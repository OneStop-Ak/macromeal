package in.macromeal.nutrition.service;

import in.macromeal.common.error.NotFoundException;
import in.macromeal.nutrition.domain.NutrientAmounts;
import in.macromeal.nutrition.domain.NutritionCalculator;
import in.macromeal.nutrition.domain.ResolvedRecipe;
import in.macromeal.nutrition.repository.Ingredient;
import in.macromeal.nutrition.repository.IngredientRepository;
import in.macromeal.nutrition.repository.Recipe;
import in.macromeal.nutrition.repository.RecipeNutrition;
import in.macromeal.nutrition.repository.RecipeNutritionRepository;
import in.macromeal.nutrition.repository.RecipeRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Loads recipe trees, runs the calculator over them and keeps the cached figures current. */
@Service
@EnableConfigurationProperties(NutritionProperties.class)
public class RecipeEngine {

    private final RecipeRepository recipes;
    private final IngredientRepository ingredients;
    private final RecipeNutritionRepository cache;
    private final Clock clock;
    private final NutritionCalculator calculator = new NutritionCalculator();

    RecipeEngine(RecipeRepository recipes, IngredientRepository ingredients,
                 RecipeNutritionRepository cache, Clock clock) {
        this.recipes = recipes;
        this.ingredients = ingredients;
        this.cache = cache;
        this.clock = clock;
    }

    /** Covers seeded recipes, which arrive by migration and so were never computed. */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void computeMissing() {
        recompute(recipes.needingComputation());
    }

    @Transactional
    public void recompute(Collection<Long> recipeIds) {
        for (var id : recipeIds) {
            var result = calculator.compute(resolve(id));
            var row = cache.findById(id).orElseGet(() -> new RecipeNutrition(id));
            row.store(result.perServing().byCode(), result.per100g().byCode(), result.inputHash(), clock.instant());
            cache.save(row);
        }
    }

    /** The whole tree in a fixed number of queries, whatever its shape. */
    @Transactional(readOnly = true)
    public ResolvedRecipe resolve(long recipeId) {
        var tree = loadTree(recipeId);
        return build(recipeId, tree, ingredientsOf(tree.values()));
    }

    @Transactional(readOnly = true)
    public Map<Long, Recipe> loadTree(long recipeId) {
        var tree = recipes.findAllById(recipes.treeIds(recipeId)).stream()
                .collect(Collectors.toMap(Recipe::getId, Function.identity()));
        if (!tree.containsKey(recipeId)) throw new NotFoundException("recipe", recipeId);
        return tree;
    }

    Map<Long, Ingredient> ingredientsOf(Collection<Recipe> tree) {
        var ids = tree.stream().flatMap(r -> r.getItems().stream())
                .map(i -> i.getIngredientId()).filter(Objects::nonNull).collect(Collectors.toSet());
        return ingredients.findAllById(ids).stream()
                .collect(Collectors.toMap(Ingredient::getId, Function.identity()));
    }

    private ResolvedRecipe build(long id, Map<Long, Recipe> tree, Map<Long, Ingredient> larder) {
        var recipe = tree.get(id);
        var parts = new ArrayList<ResolvedRecipe.Part>();
        for (var item : recipe.getItems()) {
            if (item.getComponentRecipeId() != null) {
                parts.add(new ResolvedRecipe.ComponentPart(
                        build(item.getComponentRecipeId(), tree, larder), item.getQuantityG()));
            } else {
                var ingredient = larder.get(item.getIngredientId());
                var method = Optional.ofNullable(item.getCookingMethod());
                parts.add(new ResolvedRecipe.IngredientPart(ingredient.getId(), ingredient.getSlug(),
                        new NutrientAmounts(ingredient.getNutrients()), item.getQuantityG(),
                        ResolvedRecipe.Basis.valueOf(item.getBasis()), method,
                        method.map(ingredient.getYields()::get)));
            }
        }
        return new ResolvedRecipe(id, recipe.getSlug(), ResolvedRecipe.RecipeKind.valueOf(recipe.getKind()),
                recipe.getYieldG(), Optional.ofNullable(recipe.getServingG()), List.copyOf(parts));
    }

    /** Raw grams per ingredient behind {@code finishedGrams} of the finished recipe. */
    static Map<Long, BigDecimal> rawGrams(ResolvedRecipe recipe, BigDecimal finishedGrams) {
        var out = new HashMap<Long, BigDecimal>();
        collect(recipe, finishedGrams.divide(recipe.yieldG(), MathContext.DECIMAL64), out);
        return out;
    }

    private static void collect(ResolvedRecipe recipe, BigDecimal share, Map<Long, BigDecimal> out) {
        for (var part : recipe.parts()) {
            switch (part) {
                case ResolvedRecipe.IngredientPart i -> out.merge(i.ingredientId(),
                        i.rawGrams().multiply(share, MathContext.DECIMAL64), BigDecimal::add);
                case ResolvedRecipe.ComponentPart c -> collect(c.recipe(),
                        share.multiply(c.shareOfBatch(), MathContext.DECIMAL64), out);
            }
        }
    }
}
