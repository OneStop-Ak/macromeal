package in.macromeal.subscription.service;

import in.macromeal.catalog.api.CatalogApi;
import in.macromeal.catalog.api.CatalogApi.Selection;
import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.common.error.NotFoundException;
import in.macromeal.nutrition.api.RecipePortion;
import in.macromeal.ordering.api.OrderType;
import in.macromeal.ordering.api.OrderingApi;
import in.macromeal.subscription.api.SubscriptionApi;
import in.macromeal.subscription.repository.SubscriptionRepository;
import in.macromeal.subscription.repository.SubscriptionRepository.Delivery;
import in.macromeal.subscription.repository.SubscriptionRepository.Subscription;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Service
public class SubscriptionService implements SubscriptionApi {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);

    private final SubscriptionRepository subscriptions;
    private final WalletService wallet;
    private final OrderingApi ordering;
    private final CatalogApi catalog;
    private final TransactionTemplate tx;
    private final Clock clock;

    SubscriptionService(SubscriptionRepository subscriptions, WalletService wallet, OrderingApi ordering,
                        CatalogApi catalog, TransactionTemplate tx, Clock clock) {
        this.subscriptions = subscriptions;
        this.wallet = wallet;
        this.ordering = ordering;
        this.catalog = catalog;
        this.tx = tx;
        this.clock = clock;
    }

    // ---------- customer ----------

    @Transactional
    public List<SubscriptionView> create(long userId, NewSubscription in) {
        if (in.type() == OrderType.DELIVERY && (in.address() == null || in.address().isBlank())) {
            throw new BusinessRuleException("Delivery needs an address.");
        }
        if (!in.startDate().isAfter(LocalDate.now(clock))) {
            throw new BusinessRuleException("The first meal can be tomorrow at the earliest.");
        }
        catalog.price(new Selection(in.menuItemId(), null));   // refuses a dish that is not on sale
        subscriptions.create(userId, in.menuItemId(), in.quantity(),
                in.days().stream().mapToInt(SubscriptionService::bit).sum(), in.type(), in.address(),
                in.startDate(), clock.instant());
        return mine(userId);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionView> mine(long userId) {
        return subscriptions.byUser(userId).stream().map(s -> new SubscriptionView(s.id(), s.menuItemId(), s.quantity(),
                Arrays.stream(DayOfWeek.values()).filter(d -> (s.daysMask() & bit(d)) != 0).toList(), s.orderType(),
                s.address(), s.status(), s.startDate(), subscriptions.deliveries(s.id()))).toList();
    }

    @Transactional
    public List<SubscriptionView> changeStatus(long userId, long id, Status next) {
        if (owned(userId, id).status().equals("CANCELLED")) {
            throw new BusinessRuleException("That subscription has been cancelled.");
        }
        subscriptions.setStatus(id, next.name());
        return mine(userId);
    }

    @Transactional
    public List<SubscriptionView> skip(long userId, long id, LocalDate date) {
        var s = owned(userId, id);
        if (!date.isAfter(LocalDate.now(clock)) || (s.daysMask() & bit(date.getDayOfWeek())) == 0) {
            throw new BusinessRuleException("Choose a coming day that this subscription delivers on.");
        }
        if (subscriptions.deliveryStatus(id, date).filter("PLACED"::equals).isPresent()) {
            throw new BusinessRuleException("That meal is already ordered. Cancel the order instead.");
        }
        subscriptions.recordDelivery(id, date, "SKIPPED_BY_USER", null);
        return mine(userId);
    }

    private Subscription owned(long userId, long id) {
        return subscriptions.lock(id).filter(s -> s.userId() == userId)
                .orElseThrow(() -> new NotFoundException("subscription", id));
    }

    // ---------- evening run ----------

    /**
     * Turns due subscriptions into confirmed, prepaid orders. Each one is its own
     * transaction. Safe to repeat: meals already placed are left alone, and ones
     * that failed for balance or availability are tried again.
     */
    public void placeOrdersFor(LocalDate date) {
        for (var s : subscriptions.due(date)) {
            try {
                tx.executeWithoutResult(t -> placeOne(s.id(), date));
            } catch (BusinessRuleException | NotFoundException e) {
                log.warn("subscription {} not placed for {}: {}", s.id(), date, e.getMessage());
                subscriptions.recordDelivery(s.id(), date, "UNAVAILABLE", null);
            } catch (RuntimeException e) {
                log.error("subscription {} failed for {}", s.id(), date, e);
            }
        }
    }

    private void placeOne(long id, LocalDate date) {
        // Read again under the lock: the customer may have just paused or skipped.
        var s = subscriptions.lock(id).orElseThrow();
        var done = subscriptions.deliveryStatus(id, date).filter(Set.of("PLACED", "SKIPPED_BY_USER")::contains);
        if (!s.status().equals("ACTIVE") || done.isPresent()) return;

        var selection = new Selection(s.menuItemId(), null);
        var balance = wallet.lockBalance(s.userId());
        if (ordering.quoteTotal(selection, s.quantity()) > balance) {
            subscriptions.recordDelivery(id, date, "LOW_BALANCE", null);
            return;
        }
        var placed = ordering.placePrepaid(s.userId(), "subscription:%d:%s".formatted(id, date), selection,
                s.quantity(), s.orderType(), s.address(), date);
        wallet.debitLocked(s.userId(), balance, placed.totalPaise(), "meal:order:" + placed.orderId());
        subscriptions.recordDelivery(id, date, "PLACED", placed.orderId());
    }

    /** Not transactional: one dish that is off the menu must not spoil the whole plan. */
    @Override
    public List<RecipePortion> expectedPortions(LocalDate date) {
        var out = new ArrayList<RecipePortion>();
        for (var s : subscriptions.due(date)) {
            try {
                catalog.price(new Selection(s.menuItemId(), null)).contents()
                        .forEach(p -> out.add(p.times(s.quantity())));
            } catch (BusinessRuleException | NotFoundException e) {
                log.debug("subscription {} left out of the plan: {}", s.id(), e.getMessage());
            }
        }
        return out;
    }

    private static int bit(DayOfWeek day) { return 1 << (day.getValue() - 1); }

    public enum Status { ACTIVE, PAUSED, CANCELLED }
    public record NewSubscription(long menuItemId, int quantity, Set<DayOfWeek> days, OrderType type,
                                  String address, LocalDate startDate) {}
    public record SubscriptionView(long id, long menuItemId, int quantity, List<DayOfWeek> days, OrderType type,
                                   String address, String status, LocalDate startDate, List<Delivery> deliveries) {}
}
