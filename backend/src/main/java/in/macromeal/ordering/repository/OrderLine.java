package in.macromeal.ordering.repository;

import in.macromeal.catalog.api.CatalogApi.PricedItem;
import in.macromeal.nutrition.api.NutritionCard;
import in.macromeal.nutrition.api.RecipePortion;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

/** A frozen copy of what was sold. Later recipe or price edits never reach it. */
@Entity
public class OrderLine {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private int quantity;
    private long unitPricePaise;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<RecipePortion> contents;
    @JdbcTypeCode(SqlTypes.JSON)
    private NutritionCard nutritionSnapshot;
    private String recipeVersionHash;
    private String rdaProfileCode;

    protected OrderLine() {}

    public OrderLine(PricedItem item, int quantity) {
        this.name = item.name();
        this.quantity = quantity;
        this.unitPricePaise = item.pricePaise();
        this.contents = item.contents();
        this.nutritionSnapshot = item.card();
        this.recipeVersionHash = item.versionHash();
        this.rdaProfileCode = item.card().rdaProfileCode();
    }

    public String getName() { return name; }
    public int getQuantity() { return quantity; }
    public long getUnitPricePaise() { return unitPricePaise; }
    public List<RecipePortion> getContents() { return contents; }
    public NutritionCard getNutritionSnapshot() { return nutritionSnapshot; }
}
