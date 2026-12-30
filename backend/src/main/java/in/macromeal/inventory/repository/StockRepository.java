package in.macromeal.inventory.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Plain SQL: every write is one atomic update, so concurrent orders cannot lose stock. */
@Repository
public class StockRepository {

    private final JdbcClient db;

    StockRepository(JdbcClient db) { this.db = db; }

    /** Locks the row until the transaction ends. */
    public Stock lock(long ingredientId) {
        db.sql("insert into stock_item (ingredient_id) values (?) on conflict do nothing").param(ingredientId).update();
        return db.sql("select * from stock_item where ingredient_id = ? for update").param(ingredientId)
                .query(Stock.class).single();
    }

    public void move(long ingredientId, String kind, BigDecimal grams, BigDecimal costPaise, String reference, Instant at) {
        db.sql("update stock_item set on_hand_g = on_hand_g + ? where ingredient_id = ?").params(grams, ingredientId).update();
        db.sql("""
                insert into stock_movement (ingredient_id, kind, quantity_g, cost_paise, reference, created_at)
                values (?, ?, ?, ?, ?, ?)""")
                .params(ingredientId, kind, grams, costPaise, reference, Timestamp.from(at)).update();
    }

    public void setAverageCost(long ingredientId, BigDecimal paisePerKg) {
        db.sql("update stock_item set avg_cost_paise_per_kg = ? where ingredient_id = ?").params(paisePerKg, ingredientId).update();
    }

    public void setReorderLevel(long ingredientId, BigDecimal grams) {
        db.sql("update stock_item set reorder_level_g = ? where ingredient_id = ?").params(grams, ingredientId).update();
    }

    /** Consumption for this reference that has not been given back. */
    public List<Movement> unreversed(String reference) {
        return db.sql("""
                select ingredient_id, quantity_g, cost_paise from stock_movement c
                 where reference = ? and kind = 'CONSUMPTION' and not exists (
                       select 1 from stock_movement r where r.reference = c.reference
                          and r.ingredient_id = c.ingredient_id and r.kind = 'REVERSAL')
                 order by ingredient_id""").param(reference).query(Movement.class).list();
    }

    public Map<Long, Stock> all() {
        return db.sql("select * from stock_item").query(Stock.class).list().stream()
                .collect(Collectors.toMap(Stock::ingredientId, s -> s));
    }

    public record Stock(long ingredientId, BigDecimal onHandG, BigDecimal reorderLevelG, BigDecimal avgCostPaisePerKg) {}
    public record Movement(long ingredientId, BigDecimal quantityG, BigDecimal costPaise) {}
}
