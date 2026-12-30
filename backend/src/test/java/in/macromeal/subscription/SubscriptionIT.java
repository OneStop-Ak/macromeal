package in.macromeal.subscription;

import in.macromeal.identity.api.Role;
import in.macromeal.subscription.service.SubscriptionService;
import in.macromeal.support.Kitchen;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class SubscriptionIT extends Kitchen {

    private static final List<String> EVERY_DAY =
            List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY");

    @Autowired SubscriptionService subscriptions;

    private final LocalDate tomorrow = LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(1);

    private void topUp(long user, long paise) {
        var checkout = post("/api/wallet/topups", user, Map.of("amountPaise", paise));
        for (int i = 0; i < 2; i++) post("/api/payments/" + checkout.get("paymentId").asLong() + "/simulate", user, null);
    }

    private long subscribe(long user, Dish dish) {
        return post("/api/subscriptions", user, Map.of("menuItemId", menuItemId(dish), "quantity", 1, "days", EVERY_DAY,
                "type", "PICKUP", "startDate", tomorrow.toString())).at("/0/id").asLong();
    }

    private String delivery(long user) { return get("/api/subscriptions", user).at("/0/deliveries/0/status").asText(); }
    private long balance(long user) { return get("/api/wallet", user).get("balancePaise").asLong(); }

    @Test
    void theEveningRunPlacesOncePerDayAndACancelledMealIsCredited() {
        var user = user(Role.CUSTOMER);
        topUp(user, 50000);
        assertThat(balance(user)).isEqualTo(50000);
        subscribe(user, publish(20000));

        subscriptions.placeOrdersFor(tomorrow);
        subscriptions.placeOrdersFor(tomorrow);
        assertThat(balance(user)).isEqualTo(29000);
        assertThat(delivery(user)).isEqualTo("PLACED");

        var order = get("/api/orders", user).get(0);
        assertThat(order.get("serviceDate").asText()).isEqualTo(tomorrow.toString());
        post("/api/orders/" + order.get("id").asLong() + "/cancel", user, null);
        assertThat(balance(user)).isEqualTo(50000);
    }

    @Test
    void aShortWalletIsRetriedAfterATopUp() {
        var user = user(Role.CUSTOMER);
        topUp(user, 10000);
        subscribe(user, publish(20000));
        subscriptions.placeOrdersFor(tomorrow);
        assertThat(delivery(user)).isEqualTo("LOW_BALANCE");
        assertThat(balance(user)).isEqualTo(10000);
        topUp(user, 20000);
        subscriptions.placeOrdersFor(tomorrow);
        assertThat(delivery(user)).isEqualTo("PLACED");
        assertThat(balance(user)).isEqualTo(9000);
    }

    @Test
    void skippedPausedAndUnavailableMealsAreNotCharged() {
        var skipper = user(Role.CUSTOMER);
        var pauser = user(Role.CUSTOMER);
        var unlucky = user(Role.CUSTOMER);
        var dish = publish(20000);
        var gone = publish(20000);
        for (var u : List.of(skipper, pauser, unlucky)) topUp(u, 50000);
        var skipped = subscribe(skipper, dish);
        post("/api/subscriptions/" + skipped + "/skips", skipper, Map.of("date", tomorrow.toString()));
        post("/api/subscriptions/" + subscribe(pauser, dish) + "/status", pauser, Map.of("status", "PAUSED"));
        subscribe(unlucky, gone);
        ingredient(gone.admin(), gone.slug() + "-ing", "IFCT_2017", 1, 1);   // loses its sign-off

        subscriptions.placeOrdersFor(tomorrow);
        assertThat(delivery(unlucky)).isEqualTo("UNAVAILABLE");
        for (var u : List.of(skipper, pauser, unlucky)) assertThat(balance(u)).isEqualTo(50000);
        call(HttpMethod.POST, "/api/subscriptions/" + skipped + "/skips", pauser, Map.of("date", tomorrow.toString()), 404);
    }

    @Test
    void simultaneousRunsNeverDoubleCharge() {
        var user = user(Role.CUSTOMER);
        topUp(user, 100000);
        subscribe(user, publish(20000));
        IntStream.range(0, 4).parallel().forEach(i -> subscriptions.placeOrdersFor(tomorrow));
        assertThat(balance(user)).isEqualTo(79000);
    }
}
