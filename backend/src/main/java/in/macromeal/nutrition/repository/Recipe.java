package in.macromeal.nutrition.repository;

import in.macromeal.nutrition.api.Tier;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Recipe {

    public enum Status { DRAFT, PENDING_REVIEW, VERIFIED, ARCHIVED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String slug;
    private String name;
    private String kind;
    @Enumerated(EnumType.STRING)
    private Tier tier;
    @Column(name = "yield_g")
    private BigDecimal yieldG;
    @Column(name = "serving_g")
    private BigDecimal servingG;
    private String methodNote;
    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;
    private String verifiedBy;
    private Instant verifiedAt;
    private Instant createdAt;
    private Instant updatedAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "recipe_id", nullable = false, updatable = false)
    @OrderBy("sortOrder")
    private List<RecipeItem> items = new ArrayList<>();

    protected Recipe() {}

    public Recipe(String slug, String kind, Instant now) {
        this.slug = slug;
        this.kind = kind;
        this.createdAt = now;
    }

    public void describe(String name, Tier tier, BigDecimal yieldG, BigDecimal servingG,
                         String methodNote, Instant now) {
        this.name = name;
        this.tier = tier;
        this.yieldG = yieldG;
        this.servingG = servingG;
        this.methodNote = methodNote;
        this.updatedAt = now;
    }

    /** Any status other than VERIFIED drops the sign-off with it. */
    public void moveTo(Status next) {
        this.status = next;
        this.verifiedBy = null;
        this.verifiedAt = null;
    }

    public void verify(String by, Instant at) {
        this.status = Status.VERIFIED;
        this.verifiedBy = by;
        this.verifiedAt = at;
    }

    public Long getId() { return id; }
    public String getSlug() { return slug; }
    public String getName() { return name; }
    public String getKind() { return kind; }
    public boolean isMenuItem() { return "MENU_ITEM".equals(kind); }
    public Tier getTier() { return tier; }
    public BigDecimal getYieldG() { return yieldG; }
    public BigDecimal getServingG() { return servingG; }
    public String getMethodNote() { return methodNote; }
    public Status getStatus() { return status; }
    public String getVerifiedBy() { return verifiedBy; }
    public Instant getVerifiedAt() { return verifiedAt; }
    /** Live collection: changes are persisted. */
    public List<RecipeItem> getItems() { return items; }
}
