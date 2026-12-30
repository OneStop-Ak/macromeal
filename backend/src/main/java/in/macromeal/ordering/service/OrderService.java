package in.macromeal.ordering.service;

import in.macromeal.catalog.api.CatalogApi;
import in.macromeal.catalog.api.CatalogApi.Selection;
import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.common.error.NotFoundException;
import in.macromeal.inventory.api.InventoryApi;
import in.macromeal.nutrition.api.NutritionCard;
import in.macromeal.nutrition.api.RecipePortion;
import in.macromeal.ordering.api.OrderType;
import in.macromeal.ordering.api.OrderingApi;
import in.macromeal.ordering.domain.Gst;
import in.macromeal.ordering.domain.OrderStatus;
import in.macromeal.ordering.repository.CustomerOrder;
import in.macromeal.ordering.repository.CustomerOrder.Source;
import in.macromeal.ordering.repository.OrderLine;
import in.macromeal.ordering.repository.OrderRepository;
import in.macromeal.ordering.repository.SalesQueries;
import in.macromeal.payment.api.PaymentApi;
import in.macromeal.payment.api.PaymentApi.Checkout;
import in.macromeal.payment.api.PaymentApi.PaymentCaptured;
import in.macromeal.payment.api.PaymentApi.Purpose;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

@Service
@Transactional
public class OrderService implements OrderingApi {

    private static final Set<OrderStatus> ON_THE_PASS =
            Set.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY);

    private final OrderRepository orders;
    private final SalesQueries sales;
    private final CatalogApi catalog;
    private final InventoryApi inventory;
    private final PaymentApi payments;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final int gstBasisPoints;
    private final Duration unpaidExpiry;

    OrderService(OrderRepository orders, SalesQueries sales, CatalogApi catalog, InventoryApi inventory,
                 PaymentApi payments, ApplicationEventPublisher events, Clock clock,
                 @Value("${macromeal.ordering.gst-basis-points}") int gstBasisPoints,
                 @Value("${macromeal.ordering.unpaid-order-expiry}") Duration unpaidExpiry) {
        this.orders = orders;
        this.sales = sales;
        this.catalog = catalog;
        this.inventory = inventory;
        this.payments = payments;
        this.events = events;
        this.clock = clock;
        this.gstBasisPoints = gstBasisPoints;
        this.unpaidExpiry = unpaidExpiry;
    }

    // ---------- customer ----------

    /** Prices always come from the server. Repeating the same key returns the first order. */
    public PlacedOrder place(long userId, PlaceOrder in) {
        var order = orders.findByUserIdAndIdempotencyKey(userId, in.idempotencyKey()).orElseGet(() ->
                create(userId, in.idempotencyKey(), Source.APP, in.type(), LocalDate.now(clock), in.address(), in.note(),
                        in.lines().stream().map(l -> new OrderLine(catalog.price(l.selection()), l.quantity())).toList()));
        var checkout = order.getStatus() == OrderStatus.PENDING_PAYMENT
                ? payments.start(Purpose.ORDER, order.getId(), userId, order.getTotalPaise()) : null;
        return new PlacedOrder(view(order), checkout);
    }

    private CustomerOrder create(long userId, String key, Source source, OrderType type, LocalDate serviceDate,
                                 String address, String note, List<OrderLine> lines) {
        if (type == OrderType.DELIVERY && (address == null || address.isBlank())) {
            throw new BusinessRuleException("Delivery needs an address.");
        }
        var subtotal = lines.stream().mapToLong(l -> Math.multiplyExact(l.getUnitPricePaise(), (long) l.getQuantity())).sum();
        return orders.saveAndFlush(new CustomerOrder(userId, key, source, type, serviceDate, address, note, lines,
                subtotal, Gst.on(subtotal, gstBasisPoints), clock.instant()));
    }

    @Transactional(readOnly = true)
    public List<OrderView> mine(long userId) {
        return orders.findByUserIdOrderByIdDesc(userId, Limit.of(50)).stream().map(OrderService::view).toList();
    }

    @Transactional(readOnly = true)
    public OrderView get(long userId, long orderId) {
        return orders.findById(orderId).filter(o -> o.getUserId() == userId).map(OrderService::view)
                .orElseThrow(() -> new NotFoundException("order", orderId));
    }

    public OrderView cancelMine(long userId, long orderId) {
        var order = lock(orderId);
        if (order.getUserId() != userId) throw new NotFoundException("order", orderId);
        return cancel(order);
    }

    // ---------- payment ----------

    /** Order, payment and stock commit together or not at all (ADR-001). */
    @EventListener
    public void onPaid(PaymentCaptured e) {
        if (e.purpose() != Purpose.ORDER) return;
        var order = lock(e.referenceId());
        if (order.getStatus() == OrderStatus.CANCELLED) {
            payments.refund(Purpose.ORDER, order.getId());   // paid after it expired
        } else {
            confirm(order);
        }
    }

    private void confirm(CustomerOrder order) {
        order.moveTo(OrderStatus.CONFIRMED, clock.instant());
        var cost = inventory.consume(stockReference(order), portions(order).toList());
        order.recordCost(cost.paise(), cost.complete());
    }

    private OrderView cancel(CustomerOrder order) {
        var wasConfirmed = order.getStatus() == OrderStatus.CONFIRMED;
        order.moveTo(OrderStatus.CANCELLED, clock.instant());
        if (wasConfirmed) {
            inventory.giveBack(stockReference(order));
            if (order.getSource() == Source.SUBSCRIPTION) {
                events.publishEvent(new PrepaidOrderCancelled(order.getId(), order.getUserId(), order.getTotalPaise()));
            } else {
                payments.refund(Purpose.ORDER, order.getId());
            }
        }
        return view(order);
    }

    public void expireUnpaid() {
        for (var id : orders.unpaidBefore(clock.instant().minus(unpaidExpiry))) {
            var order = lock(id);
            if (order.getStatus() == OrderStatus.PENDING_PAYMENT) cancel(order);
        }
    }

    // ---------- kitchen ----------

    @Transactional(readOnly = true)
    public List<OrderView> kitchenQueue() {
        return orders.findByStatusInAndServiceDateLessThanEqualOrderByServiceDateAscIdAsc(ON_THE_PASS, LocalDate.now(clock))
                .stream().map(OrderService::view).toList();
    }

    public OrderView advance(long orderId, OrderStatus next) {
        var order = lock(orderId);
        if (next == OrderStatus.CANCELLED) return cancel(order);
        if (next == OrderStatus.CONFIRMED) {
            throw new BusinessRuleException("Only a payment can confirm an order.");
        }
        order.moveTo(next, clock.instant());
        return view(order);
    }

    // ---------- for other modules ----------

    @Override
    @Transactional(readOnly = true)
    public long quoteTotal(Selection selection, int quantity) {
        var subtotal = Math.multiplyExact(catalog.price(selection).pricePaise(), (long) quantity);
        return subtotal + Gst.on(subtotal, gstBasisPoints);
    }

    @Override
    public Placed placePrepaid(long userId, String idempotencyKey, Selection selection, int quantity,
                               OrderType type, String address, LocalDate serviceDate) {
        var order = create(userId, idempotencyKey, Source.SUBSCRIPTION, type, serviceDate, address, null,
                List.of(new OrderLine(catalog.price(selection), quantity)));
        confirm(order);
        return new Placed(order.getId(), order.getTotalPaise());
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecipePortion> portionsToCook(LocalDate serviceDate) {
        return orders.findByStatusAndServiceDate(OrderStatus.CONFIRMED, serviceDate).stream()
                .flatMap(OrderService::portions).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Sales sales(LocalDate from, LocalDate to) {
        return new Sales(sales.days(from, to), sales.items(from, to));
    }

    // ---------- helpers ----------

    private CustomerOrder lock(long id) {
        return orders.lockById(id).orElseThrow(() -> new NotFoundException("order", id));
    }

    private static String stockReference(CustomerOrder order) { return "order:" + order.getId(); }

    private static Stream<RecipePortion> portions(CustomerOrder order) {
        return order.getLines().stream().flatMap(l -> l.getContents().stream().map(p -> p.times(l.getQuantity())));
    }

    private static OrderView view(CustomerOrder o) {
        return new OrderView(o.getId(), o.getStatus(), o.getOrderType(), o.getSource().name(), o.getServiceDate(),
                o.getAddress(), o.getNote(), o.getSubtotalPaise(), o.getGstPaise(), o.getTotalPaise(), o.getPlacedAt(),
                o.getLines().stream().map(l -> new LineView(l.getName(), l.getQuantity(), l.getUnitPricePaise(),
                        l.getContents(), l.getNutritionSnapshot())).toList());
    }

    public record LineInput(Selection selection, int quantity) {}
    public record PlaceOrder(String idempotencyKey, OrderType type, String address, String note, List<LineInput> lines) {}
    /** @param checkout null once the order no longer needs paying */
    public record PlacedOrder(OrderView order, Checkout checkout) {}
    public record OrderView(long id, OrderStatus status, OrderType type, String source, LocalDate serviceDate,
                            String address, String note, long subtotalPaise, long gstPaise, long totalPaise,
                            Instant placedAt, List<LineView> lines) {}
    public record LineView(String name, int quantity, long unitPricePaise, List<RecipePortion> contents,
                           NutritionCard nutrition) {}
}
