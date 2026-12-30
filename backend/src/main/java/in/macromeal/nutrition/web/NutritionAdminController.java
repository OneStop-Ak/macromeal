package in.macromeal.nutrition.web;

import in.macromeal.common.security.CurrentUser;
import in.macromeal.nutrition.api.Tier;
import in.macromeal.nutrition.service.NutritionAdminService;
import in.macromeal.nutrition.service.NutritionAdminService.IngredientInput;
import in.macromeal.nutrition.service.NutritionAdminService.IngredientView;
import in.macromeal.nutrition.service.NutritionAdminService.ItemInput;
import in.macromeal.nutrition.service.NutritionAdminService.RecipeInput;
import in.macromeal.nutrition.service.NutritionAdminService.RecipeView;
import in.macromeal.nutrition.service.NutritionAdminService.ReferenceView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/nutrition")
class NutritionAdminController {

    private static final String SLUG = "[a-z0-9]+(-[a-z0-9]+)*";

    private final NutritionAdminService service;

    NutritionAdminController(NutritionAdminService service) { this.service = service; }

    @GetMapping("/reference")
    ReferenceView reference() { return service.reference(); }

    @PutMapping("/rda/{nutrientCode}")
    ReferenceView saveRda(@PathVariable String nutrientCode, @Valid @RequestBody RdaBody b) {
        service.saveRda(nutrientCode, b.amount(), b.source());
        return service.reference();
    }

    @GetMapping("/ingredients")
    List<IngredientView> ingredients() { return service.listIngredients(); }

    @PutMapping("/ingredients/{slug}")
    IngredientView saveIngredient(Authentication auth, @PathVariable String slug, @Valid @RequestBody IngredientBody b) {
        return service.saveIngredient(CurrentUser.id(auth), new IngredientInput(slug, b.name(), b.foodGroup(),
                b.source(), b.sourceRef(), b.nutrients(), b.yields() == null ? Map.of() : b.yields()));
    }

    @PostMapping("/ingredients/import")
    Map<String, Integer> importIngredients(Authentication auth, @Valid @RequestBody CsvBody b) {
        return Map.of("imported", service.importIngredients(CurrentUser.id(auth), b.csv()));
    }

    @GetMapping("/recipes")
    List<RecipeView> recipes() { return service.listRecipes(); }

    @GetMapping("/recipes/{id}")
    RecipeView recipe(@PathVariable long id) { return service.getRecipe(id); }

    @PostMapping("/recipes")
    RecipeView create(@Valid @RequestBody RecipeBody b) { return service.saveRecipe(null, b.toInput()); }

    @PutMapping("/recipes/{id}")
    RecipeView update(@PathVariable long id, @Valid @RequestBody RecipeBody b) {
        return service.saveRecipe(id, b.toInput());
    }

    @PostMapping("/recipes/{id}/submit")
    RecipeView submit(@PathVariable long id) { return service.submit(id); }

    @PostMapping("/recipes/{id}/verify")
    RecipeView verify(Authentication auth, @PathVariable long id) {
        return service.verify(CurrentUser.id(auth), id);
    }

    @PostMapping("/recipes/{id}/archive")
    RecipeView archive(@PathVariable long id) { return service.archive(id); }

    record RdaBody(@NotNull @Positive BigDecimal amount, @NotBlank String source) {}
    record CsvBody(@NotBlank String csv) {}
    record IngredientBody(@NotBlank String name, String foodGroup, @NotBlank String source, String sourceRef,
                          @NotNull Map<String, @NotNull BigDecimal> nutrients,
                          Map<String, @NotNull BigDecimal> yields) {}
    record ItemBody(Long ingredientId, Long componentRecipeId, @NotNull @Positive BigDecimal quantityG,
                    boolean cooked, String cookingMethod) {}
    record RecipeBody(@NotNull @Pattern(regexp = SLUG) String slug, @NotBlank String name, boolean menuItem, Tier tier,
                      @NotNull @Positive BigDecimal yieldG, @Positive BigDecimal servingG, String methodNote,
                      @NotNull List<@Valid ItemBody> items) {
        RecipeInput toInput() {
            return new RecipeInput(slug, name, menuItem, tier, yieldG, servingG, methodNote, items.stream()
                    .map(i -> new ItemInput(i.ingredientId(), i.componentRecipeId(), i.quantityG(),
                            i.cooked(), i.cookingMethod())).toList());
        }
    }
}
