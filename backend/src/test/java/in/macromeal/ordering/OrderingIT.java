package in.macromeal.ordering;

import com.fasterxml.jackson.databind.JsonNode;
import in.macromeal.identity.api.Role;
import in.macromeal.ordering.service.OrderService;
import in.macromeal.payment.service.PaymentService;
import in.macromeal.support.Kitchen;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OrderingIT extends Kitchen {

    @Autowired PaymentService payments;
    @Autowired OrderService orders;

    private Map<String, Object> body(Dish dish, int quantity) {
        return Map.of("idempotencyKey", UUID.randomUUID().toString(), "type", "PICKUP",
                "lines", List.of(Map.of("menuItemId", menuItemId(dish), "quantity", quantity)));
    }

    private double onHand(Dish d) {
        return db.sql("select coalesce(sum(quantity_g), 0) from stock_movement where ingredient_id = ?")
                .param(d.ingredientId()).query(Double.class).single();
    }

    private String paymentStatus(JsonNode placed) {
        return db.sql("select status from payment where id = ?").param(placed.at("/checkout/paymentId").asLong())
                .query(String.class).single();
    }

    private void pay(long user, JsonNode placed) {
        call(HttpMethod.POST, "/api/payments/" + placed.at("/checkout/paymentId").asLong() + "/simulate", user, null, 200);
    }

    @Test
    void payingConfirmsOnceAndTheKitchenWalksItThrough() {
        var dish = publish(20000);
        var user = user(Role.CUSTOMER);
        var staff = user(Role.STAFF);
        var body = body(dish, 2);
        var placed = post("/api/orders", user, body);
        var id = placed.at("/order/id").asLong();
        assertThat(placed.at("/order/totalPaise").asLong()).isEqualTo(42000);
        assertThat(post("/api/orders", user, body).at("/order/id").asLong()).isEqualTo(id);

        pay(user, placed);
        pay(user, placed);
        assertThat(get("/api/orders/" + id, user).get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(onHand(dish)).isEqualTo(-200);

        var step = "/api/kitchen/orders/" + id + "/status";
        call(HttpMethod.POST, step, user, Map.of("status", "PREPARING"), 403);
        call(HttpMethod.POST, step, staff, Map.of("status", "COMPLETED"), 422);
        for (var s : List.of("PREPARING", "READY", "COMPLETED")) post(step, staff, Map.of("status", s));
        call(HttpMethod.POST, "/api/orders/" + id + "/cancel", user, null, 422);
    }

    @Test
    void cancellingAPaidOrderRestoresStockAndRefunds() {
        var dish = publish(20000);
        var user = user(Role.CUSTOMER);
        var placed = post("/api/orders", user, body(dish, 1));
        pay(user, placed);
        post("/api/orders/" + placed.at("/order/id").asLong() + "/cancel", user, null);
        assertThat(onHand(dish)).isZero();
        assertThat(paymentStatus(placed)).isEqualTo("REFUND_PENDING");
        payments.processRefunds();
        assertThat(paymentStatus(placed)).isEqualTo("REFUNDED");
    }

    @Test
    void aPaymentThatLandsAfterExpiryIsRefundedNotCooked() {
        var dish = publish(20000);
        var user = user(Role.CUSTOMER);
        var placed = post("/api/orders", user, body(dish, 1));
        var id = placed.at("/order/id").asLong();
        db.sql("update customer_order set placed_at = placed_at - interval '1 hour' where id = ?").param(id).update();
        orders.expireUnpaid();
        pay(user, placed);
        assertThat(get("/api/orders/" + id, user).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(paymentStatus(placed)).isEqualTo("REFUND_PENDING");
        assertThat(onHand(dish)).isZero();
    }

    @Test
    void theOrderKeepsTheFiguresTheCustomerSaw() {
        var dish = publish(20000);
        var user = user(Role.CUSTOMER);
        var id = post("/api/orders", user, body(dish, 1)).at("/order/id").asLong();
        ingredient(dish.admin(), dish.slug() + "-ing", "IFCT_2017", 999, 20);
        assertThat(get("/api/orders/" + id, user).at("/lines/0/nutrition/lines/0/amount").asDouble()).isEqualTo(200);
    }

    @Test
    void customersCannotSeeOrPayForEachOthersOrders() {
        var dish = publish(20000);
        var placed = post("/api/orders", user(Role.CUSTOMER), body(dish, 1));
        var other = user(Role.CUSTOMER);
        call(HttpMethod.GET, "/api/orders/" + placed.at("/order/id").asLong(), other, null, 404);
        call(HttpMethod.POST, "/api/orders/" + placed.at("/order/id").asLong() + "/cancel", other, null, 404);
        call(HttpMethod.POST, "/api/payments/" + placed.at("/checkout/paymentId").asLong() + "/simulate", other, null, 404);
    }
}
