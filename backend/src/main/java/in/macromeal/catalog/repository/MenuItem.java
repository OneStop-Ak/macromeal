package in.macromeal.catalog.repository;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class MenuItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long recipeId;
    private String description;
    private long pricePaise;
    private boolean isVeg;
    private boolean isAvailable;
    private boolean isPublished;
    private int sortOrder;

    protected MenuItem() {}

    public MenuItem(long recipeId) { this.recipeId = recipeId; }

    public void update(String description, long pricePaise, boolean veg, boolean available,
                       boolean published, int sortOrder) {
        this.description = description;
        this.pricePaise = pricePaise;
        this.isVeg = veg;
        this.isAvailable = available;
        this.isPublished = published;
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public Long getRecipeId() { return recipeId; }
    public String getDescription() { return description; }
    public long getPricePaise() { return pricePaise; }
    public boolean isVeg() { return isVeg; }
    public boolean isAvailable() { return isAvailable; }
    public boolean isPublished() { return isPublished; }
    public int getSortOrder() { return sortOrder; }
}
