package in.macromeal.nutrition.service;

import in.macromeal.nutrition.api.NutritionApi;
import in.macromeal.nutrition.api.NutritionCard;
import in.macromeal.nutrition.domain.NutritionCalculator;
import in.macromeal.nutrition.repository.Ingredient;
import in.macromeal.nutrition.repository.IngredientRepository;
import in.macromeal.nutrition.repository.Recipe;
import in.macromeal.nutrition.repository.RecipeNutrition;
import in.macromeal.nutrition.repository.RecipeNutritionRepository;
import in.macromeal.nutrition.repository.RecipeRepository;
import in.macromeal.nutrition.repository.ReferenceData;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
class NutritionQueryService implements NutritionApi {

    private final RecipeRepository recipes;
    private final RecipeNutritionRepository cache;
    private final IngredientRepository ingredients;
    private final ReferenceData reference;
    private final RecipeEngine engine;
    private final NutritionProperties props;

    NutritionQueryService(RecipeRepository recipes, RecipeNutritionRepository cache, IngredientRepository ingredients,
                          ReferenceData reference, RecipeEngine engine, NutritionProperties props) {
        this.recipes = recipes;
        this.cache = cache;
        this.ingredients = ingredients;
        this.reference = reference;
        this.engine = engine;
        this.props = props;
    }

    @Override
    public Map<Long, RecipeFacts> facts(Collection<Long> recipeIds) {
        var figures = cache.findAllById(recipeIds).stream()
                .collect(Collectors.toMap(RecipeNutrition::getRecipeId, Function.identity()));
        var out = new HashMap<Long, RecipeFacts>();
        var ref = reference();
        for (var r : recipes.findAllById(figures.keySet())) {
            var n = figures.get(r.getId());
            var verified = r.getStatus() == Recipe.Status.VERIFIED;
            var publishable = verified || (!props.blockPublicationOnUnverifiedSources()
                                           && r.getStatus() != Recipe.Status.ARCHIVED);
            out.put(r.getId(), new RecipeFacts(r.getId(), r.getSlug(), r.getName(), r.isMenuItem(), r.getTier(),
                    r.getServingG(), n.getPerServing(), n.getPer100g(), n.getInputHash(), verified, publishable,
                    card(ref, n.getPerServing(), verified)));
        }
        return out;
    }

    @Override
    public NutritionCard card(Map<String, BigDecimal> amounts, boolean verified) {
        return card(reference(), amounts, verified);
    }

    private Reference reference() {
        var profile = reference.defaultProfile();
        return new Reference(reference.nutrients(), profile, reference.rda(profile.code()));
    }

    private record Reference(List<ReferenceData.Nutrient> nutrients, ReferenceData.Profile profile,
                             List<ReferenceData.Rda> rda) {}

    private NutritionCard card(Reference ref, Map<String, BigDecimal> amounts, boolean verified) {
        var profile = ref.profile();
        // README: percentages appear only once the recipe is signed off and the reference is real.
        var confirmed = verified
                ? ref.rda().stream()
                        .filter(r -> !ReferenceData.PLACEHOLDER.equals(r.source()))
                        .collect(Collectors.toMap(ReferenceData.Rda::nutrientCode, ReferenceData.Rda::amount))
                : Map.<String, BigDecimal>of();
        var lines = ref.nutrients().stream()
                .filter(n -> n.isPublished() && amounts.containsKey(n.code()))
                .map(n -> new NutritionCard.Line(n.code(), n.displayName(), n.unit(), amounts.get(n.code()),
                        NutritionCalculator.percentOfRda(amounts.get(n.code()), confirmed.get(n.code())).orElse(null)))
                .toList();
        var hasPercent = lines.stream().anyMatch(l -> l.percentRda() != null);
        return new NutritionCard(lines, verified, hasPercent ? profile.code() : null,
                hasPercent ? profile.displayName() : null, props.toleranceDisclosure());
    }

    @Override
    public Map<Long, BigDecimal> rawIngredientsFor(long recipeId, BigDecimal finishedGrams) {
        return RecipeEngine.rawGrams(engine.resolve(recipeId), finishedGrams);
    }

    @Override
    public Map<Long, String> ingredientNames() {
        return ingredients.findAll().stream().collect(Collectors.toMap(Ingredient::getId, Ingredient::getName));
    }
}
