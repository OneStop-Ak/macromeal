package in.macromeal.nutrition.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** Cached result of the calculator, written when a recipe or its inputs change (ADR-004). */
@Entity
public class RecipeNutrition {
    @Id
    private Long recipeId;
    private Instant computedAt;
    private String inputHash;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, BigDecimal> perServing;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "per_100g")
    private Map<String, BigDecimal> per100g;
    private BigDecimal energyKcal;
    @Column(name = "protein_g")
    private BigDecimal proteinG;
    @Column(name = "carbohydrate_g")
    private BigDecimal carbohydrateG;
    @Column(name = "fat_g")
    private BigDecimal fatG;
    @Column(name = "fiber_g")
    private BigDecimal fiberG;
    private boolean isStale;

    protected RecipeNutrition() {}

    public RecipeNutrition(long recipeId) { this.recipeId = recipeId; }

    public void store(Map<String, BigDecimal> perServing, Map<String, BigDecimal> per100g,
                      String inputHash, Instant now) {
        this.perServing = perServing;
        this.per100g = per100g;
        this.inputHash = inputHash;
        this.computedAt = now;
        this.energyKcal = perServing.getOrDefault("energy_kcal", BigDecimal.ZERO);
        this.proteinG = perServing.getOrDefault("protein_g", BigDecimal.ZERO);
        this.carbohydrateG = perServing.getOrDefault("carbohydrate_g", BigDecimal.ZERO);
        this.fatG = perServing.getOrDefault("fat_g", BigDecimal.ZERO);
        this.fiberG = perServing.get("fiber_g");
        this.isStale = false;
    }

    public Long getRecipeId() { return recipeId; }
    public String getInputHash() { return inputHash; }
    public Map<String, BigDecimal> getPerServing() { return perServing; }
    public Map<String, BigDecimal> getPer100g() { return per100g; }
}
