package in.macromeal.nutrition.service;

import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.common.error.NotFoundException;
import in.macromeal.identity.api.Role;
import in.macromeal.identity.api.UserDirectory;
import in.macromeal.nutrition.api.Tier;
import in.macromeal.nutrition.domain.CsvRows;
import in.macromeal.nutrition.domain.ResolvedRecipe.MissingYieldFactorException;
import in.macromeal.nutrition.repository.Ingredient;
import in.macromeal.nutrition.repository.IngredientRepository;
import in.macromeal.nutrition.repository.Recipe;
import in.macromeal.nutrition.repository.Recipe.Status;
import in.macromeal.nutrition.repository.RecipeItem;
import in.macromeal.nutrition.repository.RecipeNutritionRepository;
import in.macromeal.nutrition.repository.RecipeRepository;
import in.macromeal.nutrition.repository.ReferenceData;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Everything the recipe builder and the nutritionist do. */
@Service
@Transactional
public class NutritionAdminService {

    private static final Set<String> REQUIRED = Set.of("energy_kcal", "protein_g", "carbohydrate_g", "fat_g");
    private static final Set<String> SOURCES = Set.of("IFCT_2017", "PRODUCT_LABEL", "LAB_REPORT", "ESTIMATE");
    private static final Set<String> INFO_COLUMNS = Set.of("slug", "name", "food_group", "source", "source_ref");

    private final IngredientRepository ingredients;
    private final RecipeRepository recipes;
    private final RecipeNutritionRepository cache;
    private final ReferenceData reference;
    private final RecipeEngine engine;
    private final UserDirectory users;
    private final NutritionProperties props;
    private final Clock clock;

    NutritionAdminService(IngredientRepository ingredients, RecipeRepository recipes, RecipeNutritionRepository cache,
                          ReferenceData reference, RecipeEngine engine, UserDirectory users,
                          NutritionProperties props, Clock clock) {
        this.ingredients = ingredients;
        this.recipes = recipes;
        this.cache = cache;
        this.reference = reference;
        this.engine = engine;
        this.users = users;
        this.props = props;
        this.clock = clock;
    }

    // ---------- reference data ----------

    @Transactional(readOnly = true)
    public ReferenceView reference() {
        var profile = reference.defaultProfile();
        return new ReferenceView(reference.nutrients(), reference.cookingMethods(), profile,
                reference.rda(profile.code()));
    }

    public void saveRda(String nutrientCode, BigDecimal amount, String source) {
        if (ReferenceData.PLACEHOLDER.equalsIgnoreCase(source.strip())) {
            throw new BusinessRuleException("Cite the real document, for example ICMR_NIN_2020.");
        }
        requireKnown("nutrient", Set.of(nutrientCode), nutrientCodes());
        reference.saveRda(reference.defaultProfile().code(), nutrientCode, amount, source.strip());
    }

    // ---------- ingredients ----------

    @Transactional(readOnly = true)
    public List<IngredientView> listIngredients() {
        return ingredients.findAllByOrderByName().stream().map(NutritionAdminService::view).toList();
    }

    public IngredientView saveIngredient(long userId, IngredientInput in) {
        requireKnown("nutrient", in.nutrients().keySet(), nutrientCodes());
        requireKnown("cooking method", in.yields().keySet(), Set.copyOf(reference.cookingMethods()));
        // A missing macro would silently count as zero in every dish that uses it.
        var missing = REQUIRED.stream().filter(c -> !in.nutrients().containsKey(c)).sorted().toList();
        if (!missing.isEmpty()) {
            throw new BusinessRuleException("%s needs a value for %s (0 is allowed)."
                    .formatted(in.slug(), String.join(", ", missing)));
        }
        if (in.nutrients().values().stream().anyMatch(v -> v.signum() < 0)
                || in.yields().values().stream().anyMatch(v -> v.signum() <= 0 || v.compareTo(BigDecimal.valueOf(4)) > 0)) {
            throw new BusinessRuleException(in.slug() + ": nutrients cannot be negative, and yields must be above 0 and at most 4.");
        }
        if (!SOURCES.contains(in.source())) {
            throw new BusinessRuleException(in.slug() + ": source must be one of " + SOURCES.stream().sorted().toList());
        }
        var estimate = in.source().equals("ESTIMATE");
        if (!estimate && (in.sourceRef() == null || in.sourceRef().isBlank())) {
            throw new BusinessRuleException(in.slug() + ": a confirmed source needs a reference, such as the IFCT food code.");
        }

        var now = clock.instant();
        var entity = ingredients.findBySlug(in.slug()).orElseGet(() -> new Ingredient(in.slug(), now));
        entity.describe(in.name().strip(), in.foodGroup(), now);
        entity.cite(in.source(), in.sourceRef(), estimate ? null : signature(userId), estimate ? null : now);
        replace(entity.getNutrients(), in.nutrients());
        replace(entity.getYields(), in.yields());
        ingredients.saveAndFlush(entity);

        refresh(recipes.dependentsOfIngredient(entity.getId()));
        return view(entity);
    }

    /**
     * All rows or none. Columns: slug, name, food_group, source, source_ref, any
     * nutrient code, and yield:METHOD for cooking yields. IFCT prints energy in
     * kJ, so convert it before filling energy_kcal.
     */
    public int importIngredients(long userId, String csv) {
        try {
            var rows = CsvRows.parse(csv);
            for (var row : rows) {
                var nutrients = new HashMap<String, BigDecimal>();
                var yields = new HashMap<String, BigDecimal>();
                row.forEach((column, value) -> {
                    if (column.startsWith("yield:")) yields.put(column.substring(6), new BigDecimal(value));
                    else if (!INFO_COLUMNS.contains(column)) nutrients.put(column, new BigDecimal(value));
                });
                if (!row.keySet().containsAll(Set.of("slug", "name", "source"))) {
                    throw new BusinessRuleException("Every row needs slug, name and source.");
                }
                saveIngredient(userId, new IngredientInput(row.get("slug"), row.get("name"), row.get("food_group"),
                        row.get("source"), row.get("source_ref"), nutrients, yields));
            }
            return rows.size();
        } catch (NumberFormatException e) {
            throw new BusinessRuleException("The file has a value that is not a number.");
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("The file could not be read: " + e.getMessage());
        }
    }

    // ---------- recipes ----------

    @Transactional(readOnly = true)
    public List<RecipeView> listRecipes() {
        return recipes.findAllByOrderByName().stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public RecipeView getRecipe(long id) {
        return view(find(id));
    }

    /** Creates when {@code id} is null. Editing always returns the recipe to DRAFT. */
    public RecipeView saveRecipe(Long id, RecipeInput in) {
        if (in.menuItem() && (in.tier() == null || in.servingG() == null)) {
            throw new BusinessRuleException("A menu item needs a tier and a serving size.");
        }
        if (id == null && recipes.findBySlug(in.slug()).isPresent()) {
            throw new BusinessRuleException("The slug '" + in.slug() + "' is already used.");
        }
        var kind = in.menuItem() ? "MENU_ITEM" : "COMPONENT";
        var now = clock.instant();
        var recipe = id == null ? new Recipe(in.slug(), kind, now) : find(id);
        if (!recipe.getSlug().equals(in.slug()) || !recipe.getKind().equals(kind)) {
            // Printed QR codes point at the slug.
            throw new BusinessRuleException("A recipe's slug and kind cannot change after it is created.");
        }
        var ancestors = id == null ? Set.<Long>of() : Set.copyOf(recipes.dependentsOfRecipe(id));
        var items = new ArrayList<RecipeItem>();
        for (var i : in.items()) {
            checkItem(i, id, ancestors);
            items.add(new RecipeItem(i.ingredientId(), i.componentRecipeId(), i.quantityG(),
                    i.componentRecipeId() != null || i.cooked() ? "COOKED" : "RAW", i.cookingMethod(), items.size()));
        }
        recipe.describe(in.name().strip(), in.tier(), in.yieldG(), in.servingG(), in.methodNote(), now);
        recipe.getItems().clear();
        recipe.getItems().addAll(items);
        recipe.moveTo(Status.DRAFT);
        recipes.saveAndFlush(recipe);

        compute(List.of(recipe.getId()));
        refresh(ancestors);
        return view(recipe);
    }

    private void checkItem(ItemInput i, Long recipeId, Set<Long> ancestors) {
        if ((i.ingredientId() == null) == (i.componentRecipeId() == null)) {
            throw new BusinessRuleException("Each line needs either an ingredient or a component.");
        }
        if (i.componentRecipeId() != null) {
            if (i.componentRecipeId().equals(recipeId) || ancestors.contains(i.componentRecipeId())) {
                throw new BusinessRuleException("That component already contains this recipe, which would be a loop.");
            }
            if (find(i.componentRecipeId()).isMenuItem()) {
                throw new BusinessRuleException("Only a component recipe can go inside another recipe.");
            }
        } else {
            if (!ingredients.existsById(i.ingredientId())) {
                throw new NotFoundException("ingredient", i.ingredientId());
            }
            if (i.cooked() && i.cookingMethod() == null) {
                throw new BusinessRuleException("A cooked weight needs a cooking method.");
            }
        }
    }

    public RecipeView submit(long id) {
        var recipe = find(id);
        if (recipe.getStatus() != Status.DRAFT) {
            throw new BusinessRuleException("Only a draft can be sent for review.");
        }
        recipe.moveTo(Status.PENDING_REVIEW);
        return view(recipe);
    }

    public RecipeView archive(long id) {
        var recipe = find(id);
        recipe.moveTo(Status.ARCHIVED);
        return view(recipe);
    }

    /** The sign-off. Only a nutritionist may give it; an admin cannot stand in. */
    public RecipeView verify(long userId, long id) {
        if (users.get(userId).role() != Role.NUTRITIONIST) {
            throw new BusinessRuleException("Only a nutritionist can verify a recipe.");
        }
        var by = signature(userId);
        var recipe = find(id);
        if (recipe.getStatus() != Status.PENDING_REVIEW) {
            throw new BusinessRuleException("Only a recipe in review can be verified.");
        }
        var blockers = blockers(recipe);
        if (!blockers.isEmpty()) {
            throw new BusinessRuleException("Not ready to verify: " + String.join("; ", blockers) + ".");
        }
        recipe.verify(by, clock.instant());
        return view(recipe);
    }

    private List<String> blockers(Recipe recipe) {
        var out = new ArrayList<String>();
        if (recipe.getItems().isEmpty()) out.add("it has no ingredients");
        var tree = engine.loadTree(recipe.getId());
        tree.values().stream()
                .filter(r -> !r.getId().equals(recipe.getId()) && r.getStatus() != Status.VERIFIED)
                .map(r -> "component '" + r.getName() + "' is not verified").sorted().forEach(out::add);
        if (props.blockPublicationOnUnverifiedSources()) {
            engine.ingredientsOf(tree.values()).values().stream()
                    .filter(i -> i.getSource().equals("ESTIMATE"))
                    .map(i -> "'" + i.getName() + "' is still an estimate").sorted().forEach(out::add);
            if (reference.rda(reference.defaultProfile().code()).stream()
                    .anyMatch(r -> r.source().equals(ReferenceData.PLACEHOLDER))) {
                out.add("some RDA values are still placeholders");
            }
        }
        return out;
    }

    // ---------- helpers ----------

    /** Inputs changed underneath these recipes: recompute, and withdraw any sign-off on the old figures. */
    private void refresh(Collection<Long> ids) {
        compute(ids);
        recipes.findAllById(ids).stream().filter(r -> r.getStatus() == Status.VERIFIED)
                .forEach(r -> r.moveTo(Status.PENDING_REVIEW));
    }

    private void compute(Collection<Long> ids) {
        try {
            engine.recompute(ids);
        } catch (MissingYieldFactorException e) {
            throw new BusinessRuleException(e.getMessage());
        }
    }

    private String signature(long userId) {
        var name = users.get(userId).name();
        if (name == null || name.isBlank()) {
            throw new BusinessRuleException("Add your name to your profile first; it is recorded with the sign-off.");
        }
        return name;
    }

    private Set<String> nutrientCodes() {
        return reference.nutrients().stream().map(ReferenceData.Nutrient::code).collect(Collectors.toSet());
    }

    private static void requireKnown(String what, Set<String> given, Set<String> known) {
        var unknown = given.stream().filter(k -> !known.contains(k)).sorted().toList();
        if (!unknown.isEmpty()) {
            throw new BusinessRuleException("Unknown " + what + ": " + String.join(", ", unknown));
        }
    }

    private static void replace(Map<String, BigDecimal> target, Map<String, BigDecimal> values) {
        target.keySet().retainAll(values.keySet());
        values.forEach((k, v) -> {
            var old = target.get(k);
            if (old == null || old.compareTo(v) != 0) target.put(k, v);
        });
    }

    private Recipe find(long id) {
        return recipes.findById(id).orElseThrow(() -> new NotFoundException("recipe", id));
    }

    private static IngredientView view(Ingredient i) {
        return new IngredientView(i.getId(), i.getSlug(), i.getName(), i.getFoodGroup(), i.getSource(),
                i.getSourceRef(), i.getVerifiedBy(), Map.copyOf(i.getNutrients()), Map.copyOf(i.getYields()));
    }

    private RecipeView view(Recipe r) {
        var items = r.getItems().stream().map(i -> new ItemInput(i.getIngredientId(), i.getComponentRecipeId(),
                i.getQuantityG(), i.getBasis().equals("COOKED"), i.getCookingMethod())).toList();
        var figures = cache.findById(r.getId());
        return new RecipeView(r.getId(), r.getSlug(), r.getName(), r.isMenuItem(), r.getTier(), r.getYieldG(),
                r.getServingG(), r.getMethodNote(), r.getStatus().name(), r.getVerifiedBy(), r.getVerifiedAt(), items,
                figures.map(n -> n.getPerServing()).orElse(Map.of()));
    }

    public record ReferenceView(List<ReferenceData.Nutrient> nutrients, List<String> cookingMethods,
                                ReferenceData.Profile rdaProfile, List<ReferenceData.Rda> rda) {}
    public record IngredientInput(String slug, String name, String foodGroup, String source, String sourceRef,
                                  Map<String, BigDecimal> nutrients, Map<String, BigDecimal> yields) {}
    public record IngredientView(long id, String slug, String name, String foodGroup, String source, String sourceRef,
                                 String verifiedBy, Map<String, BigDecimal> nutrients, Map<String, BigDecimal> yields) {}
    public record ItemInput(Long ingredientId, Long componentRecipeId, BigDecimal quantityG,
                            boolean cooked, String cookingMethod) {}
    public record RecipeInput(String slug, String name, boolean menuItem, Tier tier, BigDecimal yieldG,
                              BigDecimal servingG, String methodNote, List<ItemInput> items) {}
    public record RecipeView(long id, String slug, String name, boolean menuItem, Tier tier, BigDecimal yieldG,
                             BigDecimal servingG, String methodNote, String status, String verifiedBy,
                             Instant verifiedAt, List<ItemInput> items, Map<String, BigDecimal> perServing) {}
}
