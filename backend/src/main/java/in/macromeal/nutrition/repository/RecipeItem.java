package in.macromeal.nutrition.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;

/** Points at an ingredient or at a component recipe, never both. */
@Entity
public class RecipeItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long ingredientId;
    private Long componentRecipeId;
    @Column(name = "quantity_g")
    private BigDecimal quantityG;
    private String basis;
    private String cookingMethod;
    private int sortOrder;

    protected RecipeItem() {}

    public RecipeItem(Long ingredientId, Long componentRecipeId, BigDecimal quantityG,
                      String basis, String cookingMethod, int sortOrder) {
        this.ingredientId = ingredientId;
        this.componentRecipeId = componentRecipeId;
        this.quantityG = quantityG;
        this.basis = basis;
        this.cookingMethod = cookingMethod;
        this.sortOrder = sortOrder;
    }

    public Long getIngredientId() { return ingredientId; }
    public Long getComponentRecipeId() { return componentRecipeId; }
    public BigDecimal getQuantityG() { return quantityG; }
    public String getBasis() { return basis; }
    public String getCookingMethod() { return cookingMethod; }
}
