package in.macromeal.catalog.repository;

import in.macromeal.catalog.api.FlexGroup;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;

@Entity
public class FlexOption {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long recipeId;
    @Enumerated(EnumType.STRING)
    private FlexGroup flexGroup;
    @Column(name = "portion_g")
    private BigDecimal portionG;
    private long pricePaise;
    private int maxPortions;
    private boolean isVeg;
    private boolean isAvailable;

    protected FlexOption() {}

    public FlexOption(long recipeId) { this.recipeId = recipeId; }

    public void update(FlexGroup group, BigDecimal portionG, long pricePaise, int maxPortions,
                       boolean veg, boolean available) {
        this.flexGroup = group;
        this.portionG = portionG;
        this.pricePaise = pricePaise;
        this.maxPortions = maxPortions;
        this.isVeg = veg;
        this.isAvailable = available;
    }

    public Long getId() { return id; }
    public Long getRecipeId() { return recipeId; }
    public FlexGroup getFlexGroup() { return flexGroup; }
    public BigDecimal getPortionG() { return portionG; }
    public long getPricePaise() { return pricePaise; }
    public int getMaxPortions() { return maxPortions; }
    public boolean isVeg() { return isVeg; }
    public boolean isAvailable() { return isAvailable; }
}
