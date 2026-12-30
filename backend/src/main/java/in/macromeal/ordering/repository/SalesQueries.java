package in.macromeal.ordering.repository;

import in.macromeal.ordering.api.OrderingApi.Day;
import in.macromeal.ordering.api.OrderingApi.Item;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public class SalesQueries {

    private static final String SOLD = " o.status in ('CONFIRMED', 'PREPARING', 'READY', 'COMPLETED') and o.service_date between ? and ? ";

    private final JdbcClient db;

    SalesQueries(JdbcClient db) { this.db = db; }

    public List<Day> days(LocalDate from, LocalDate to) {
        return db.sql("select o.service_date as date, count(*) as orders, sum(o.subtotal_paise) as revenue_paise, "
                        + "coalesce(sum(o.cogs_paise), 0) as cogs_paise, bool_and(coalesce(o.cogs_complete, false)) as cogs_complete "
                        + "from customer_order o where" + SOLD + "group by o.service_date order by o.service_date")
                .params(from, to).query(Day.class).list();
    }

    public List<Item> items(LocalDate from, LocalDate to) {
        return db.sql("select l.name, sum(l.quantity) as quantity, sum(l.quantity * l.unit_price_paise) as revenue_paise "
                        + "from order_line l join customer_order o on o.id = l.order_id where" + SOLD
                        + "group by l.name order by revenue_paise desc")
                .params(from, to).query(Item.class).list();
    }
}
