package in.macromeal.nutrition.repository;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Composition is per 100 g of edible raw weight, always (ADR-003). */
@Entity
public class Ingredient {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String slug;
    private String name;
    private String foodGroup;
    private String source;
    private String sourceRef;
    private String verifiedBy;
    private Instant verifiedAt;
    private boolean isActive = true;
    private Instant createdAt;
    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(name = "ingredient_nutrient", joinColumns = @JoinColumn(name = "ingredient_id"))
    @MapKeyColumn(name = "nutrient_code")
    @Column(name = "amount_per_100g")
    private Map<String, BigDecimal> nutrients = new HashMap<>();

    @ElementCollection
    @CollectionTable(name = "ingredient_yield", joinColumns = @JoinColumn(name = "ingredient_id"))
    @MapKeyColumn(name = "cooking_method")
    @Column(name = "yield_factor")
    private Map<String, BigDecimal> yields = new HashMap<>();

    protected Ingredient() {}

    public Ingredient(String slug, Instant now) {
        this.slug = slug;
        this.createdAt = now;
    }

    public void describe(String name, String foodGroup, Instant now) {
        this.name = name;
        this.foodGroup = foodGroup;
        this.updatedAt = now;
    }

    public void cite(String source, String sourceRef, String verifiedBy, Instant verifiedAt) {
        this.source = source;
        this.sourceRef = sourceRef;
        this.verifiedBy = verifiedBy;
        this.verifiedAt = verifiedAt;
    }

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getFoodGroup() { return foodGroup; }
    public String getSource() { return source; }
    public String getSourceRef() { return sourceRef; }
    public String getVerifiedBy() { return verifiedBy; }
    /** Live collection: changes are persisted. */
    public Map<String, BigDecimal> getNutrients() { return nutrients; }
    /** Live collection: changes are persisted. */
    public Map<String, BigDecimal> getYields() { return yields; }
}
