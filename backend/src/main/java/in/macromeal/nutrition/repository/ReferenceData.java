package in.macromeal.nutrition.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

/** Small lookup tables: the nutrient dictionary, cooking methods and RDA values. */
@Repository
public class ReferenceData {

    public static final String PLACEHOLDER = "PLACEHOLDER_VERIFY";

    private final JdbcClient db;

    ReferenceData(JdbcClient db) { this.db = db; }

    public List<Nutrient> nutrients() {
        return db.sql("select code, display_name, unit, is_published from nutrient order by display_order")
                .query(Nutrient.class).list();
    }

    public List<String> cookingMethods() {
        return db.sql("select code from cooking_method order by code").query(String.class).list();
    }

    public Profile defaultProfile() {
        return db.sql("select code, display_name from rda_profile where is_default").query(Profile.class).single();
    }

    public List<Rda> rda(String profileCode) {
        return db.sql("select nutrient_code, amount, source from rda_reference where profile_code = ? order by nutrient_code")
                .param(profileCode).query(Rda.class).list();
    }

    public void saveRda(String profileCode, String nutrientCode, BigDecimal amount, String source) {
        db.sql("""
                insert into rda_reference (profile_code, nutrient_code, amount, source) values (?, ?, ?, ?)
                on conflict (profile_code, nutrient_code)
                do update set amount = excluded.amount, source = excluded.source""")
                .params(profileCode, nutrientCode, amount, source).update();
    }

    public record Nutrient(String code, String displayName, String unit, boolean isPublished) {}
    public record Profile(String code, String displayName) {}
    public record Rda(String nutrientCode, BigDecimal amount, String source) {}
}
