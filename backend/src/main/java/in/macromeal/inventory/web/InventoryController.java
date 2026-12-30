package in.macromeal.inventory.web;

import in.macromeal.inventory.service.InventoryService;
import in.macromeal.inventory.service.InventoryService.StockView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/admin/inventory")
class InventoryController {

    private final InventoryService inventory;

    InventoryController(InventoryService inventory) { this.inventory = inventory; }

    @GetMapping
    List<StockView> list() { return inventory.list(); }

    @PostMapping("/{ingredientId}/purchases")
    List<StockView> purchase(@PathVariable long ingredientId, @Valid @RequestBody Purchase b) {
        inventory.purchase(ingredientId, b.grams(), b.totalPaise(), b.reference());
        return inventory.list();
    }

    @PostMapping("/{ingredientId}/wastage")
    List<StockView> waste(@PathVariable long ingredientId, @Valid @RequestBody Wastage b) {
        inventory.waste(ingredientId, b.grams(), b.reason());
        return inventory.list();
    }

    @PutMapping("/{ingredientId}/count")
    List<StockView> count(@PathVariable long ingredientId, @Valid @RequestBody Count b) {
        inventory.count(ingredientId, b.grams(), b.reorderLevelG());
        return inventory.list();
    }

    record Purchase(@NotNull @Positive BigDecimal grams, @Positive long totalPaise, String reference) {}
    record Wastage(@NotNull @Positive BigDecimal grams, @NotBlank String reason) {}
    record Count(@NotNull @PositiveOrZero BigDecimal grams, @NotNull @PositiveOrZero BigDecimal reorderLevelG) {}
}
