package in.macromeal.catalog.web;

import in.macromeal.catalog.api.CatalogApi.Pick;
import in.macromeal.catalog.api.CatalogApi.PricedItem;
import in.macromeal.catalog.api.CatalogApi.Selection;
import in.macromeal.catalog.api.FlexGroup;
import in.macromeal.catalog.service.CatalogService;
import in.macromeal.catalog.service.CatalogService.Dish;
import in.macromeal.catalog.service.CatalogService.DishInput;
import in.macromeal.catalog.service.CatalogService.Option;
import in.macromeal.catalog.service.CatalogService.OptionInput;
import in.macromeal.nutrition.api.Tier;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api")
class CatalogController {

    private final CatalogService catalog;

    CatalogController(CatalogService catalog) { this.catalog = catalog; }

    @GetMapping("/menu")
    List<Dish> menu(@RequestParam(required = false) Tier tier) { return catalog.menu(tier); }

    /** Where the QR code on a table card lands. */
    @GetMapping("/menu/{slug}")
    Dish dish(@PathVariable String slug) { return catalog.dish(slug); }

    @GetMapping("/flex/options")
    List<Option> flexOptions() { return catalog.flexMenu(); }

    @PostMapping("/flex/quote")
    PricedItem quote(@Valid @RequestBody Bowl b) { return catalog.price(new Selection(null, b.picks())); }

    @GetMapping("/admin/menu")
    List<Dish> adminMenu() { return catalog.dishes(); }

    @PutMapping("/admin/menu/{recipeId}")
    List<Dish> saveDish(@PathVariable long recipeId, @Valid @RequestBody DishBody b) {
        catalog.saveDish(recipeId, new DishInput(b.description(), b.pricePaise(), b.veg(), b.available(),
                b.published(), b.sortOrder()));
        return catalog.dishes();
    }

    @GetMapping("/admin/flex")
    List<Option> adminOptions() { return catalog.allOptions(); }

    @PutMapping("/admin/flex/{recipeId}")
    List<Option> saveOption(@PathVariable long recipeId, @Valid @RequestBody OptionBody b) {
        catalog.saveOption(recipeId, new OptionInput(b.group(), b.portionG(), b.pricePaise(), b.maxPortions(),
                b.veg(), b.available()));
        return catalog.allOptions();
    }

    record Bowl(@NotNull @Size(min = 1, max = 20) List<@NotNull Pick> picks) {}
    record DishBody(@Size(max = 500) String description, @Positive long pricePaise, boolean veg, boolean available,
                    boolean published, int sortOrder) {}
    record OptionBody(@NotNull FlexGroup group,
                      @NotNull @Positive BigDecimal portionG, @Min(0) long pricePaise,
                      @Min(1) @Max(5) int maxPortions, boolean veg, boolean available) {}
}
