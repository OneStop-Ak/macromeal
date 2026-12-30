package in.macromeal.subscription.repository;

import in.macromeal.ordering.api.OrderType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class SubscriptionRepository {

    private final JdbcClient db;

    SubscriptionRepository(JdbcClient db) { this.db = db; }

    public long create(long userId, long menuItemId, int quantity, int daysMask, OrderType type, String address,
                       LocalDate start, Instant now) {
        return db.sql("""
                insert into subscription (user_id, menu_item_id, quantity, days_mask, order_type, address, start_date, created_at)
                values (?, ?, ?, ?, ?, ?, ?, ?) returning id""")
                .params(userId, menuItemId, quantity, daysMask, type.name(), address, start, Timestamp.from(now))
                .query(Long.class).single();
    }

    public List<Subscription> byUser(long userId) {
        return db.sql("select * from subscription where user_id = ? and status <> 'CANCELLED' order by id desc")
                .param(userId).query(Subscription.class).list();
    }

    /** Locked, so pausing or skipping cannot race the evening run. */
    public Optional<Subscription> lock(long id) {
        return db.sql("select * from subscription where id = ? for update").param(id).query(Subscription.class).optional();
    }

    public void setStatus(long id, String status) {
        db.sql("update subscription set status = ? where id = ?").params(status, id).update();
    }

    /** Active, due on the date, and neither placed nor skipped by the customer. */
    public List<Subscription> due(LocalDate date) {
        return db.sql("""
                select s.* from subscription s
                 where s.status = 'ACTIVE' and s.start_date <= :date and (s.days_mask & :bit) <> 0
                   and not exists (select 1 from subscription_delivery d
                        where d.subscription_id = s.id and d.delivery_date = :date
                          and d.status in ('PLACED', 'SKIPPED_BY_USER'))
                 order by s.id""")
                .param("date", date).param("bit", 1 << (date.getDayOfWeek().getValue() - 1))
                .query(Subscription.class).list();
    }

    public Optional<String> deliveryStatus(long id, LocalDate date) {
        return db.sql("select status from subscription_delivery where subscription_id = ? and delivery_date = ?")
                .params(id, date).query(String.class).optional();
    }

    public void recordDelivery(long id, LocalDate date, String status, Long orderId) {
        db.sql("""
                insert into subscription_delivery (subscription_id, delivery_date, status, order_id)
                values (?, ?, ?, cast(? as bigint))
                on conflict (subscription_id, delivery_date)
                do update set status = excluded.status, order_id = excluded.order_id""")
                .params(id, date, status, orderId).update();
    }

    public List<Delivery> deliveries(long id) {
        return db.sql("select delivery_date, status, order_id from subscription_delivery where subscription_id = ? order by delivery_date desc limit 14")
                .param(id).query(Delivery.class).list();
    }

    public record Subscription(long id, long userId, long menuItemId, int quantity, int daysMask, OrderType orderType,
                               String address, String status, LocalDate startDate) {}
    public record Delivery(LocalDate deliveryDate, String status, Long orderId) {}
}
