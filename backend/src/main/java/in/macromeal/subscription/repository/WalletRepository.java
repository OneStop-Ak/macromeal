package in.macromeal.subscription.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Repository
public class WalletRepository {

    private final JdbcClient db;

    WalletRepository(JdbcClient db) { this.db = db; }

    /** Creates the wallet if needed and locks it until the transaction ends. */
    public long lockBalance(long userId) {
        db.sql("insert into wallet_account (user_id) values (?) on conflict do nothing").param(userId).update();
        return db.sql("select balance_paise from wallet_account where user_id = ? for update").param(userId)
                .query(Long.class).single();
    }

    public void book(long userId, String kind, long amountPaise, long balanceAfter, String reference, Instant now) {
        db.sql("update wallet_account set balance_paise = ? where user_id = ?").params(balanceAfter, userId).update();
        db.sql("""
                insert into wallet_entry (user_id, kind, amount_paise, balance_after_paise, reference, created_at)
                values (?, ?, ?, ?, ?, ?)""")
                .params(userId, kind, amountPaise, balanceAfter, reference, Timestamp.from(now)).update();
    }

    public boolean isBooked(String reference) {
        return db.sql("select count(*) from wallet_entry where reference = ?").param(reference).query(Long.class).single() > 0;
    }

    public long balance(long userId) {
        return db.sql("select balance_paise from wallet_account where user_id = ?").param(userId)
                .query(Long.class).optional().orElse(0L);
    }

    public List<Entry> entries(long userId) {
        return db.sql("select kind, amount_paise, balance_after_paise, created_at from wallet_entry where user_id = ? order by id desc limit 100")
                .param(userId).query(Entry.class).list();
    }

    public long createTopup(long userId, long amountPaise, Instant now) {
        return db.sql("insert into wallet_topup (user_id, amount_paise, created_at) values (?, ?, ?) returning id")
                .params(userId, amountPaise, Timestamp.from(now)).query(Long.class).single();
    }

    public record Entry(String kind, long amountPaise, long balanceAfterPaise, Instant createdAt) {}
}
