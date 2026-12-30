package in.macromeal.ordering.repository;

import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.ordering.api.OrderType;
import in.macromeal.ordering.domain.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
public class CustomerOrder {

    public enum Source { APP, SUBSCRIPTION }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long userId;
    private String idempotencyKey;
    @Enumerated(EnumType.STRING)
    private Source source;
    @Enumerated(EnumType.STRING)
    private OrderType orderType;
    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.PENDING_PAYMENT;
    private LocalDate serviceDate;
    private String address;
    private String note;
    private long subtotalPaise;
    private long gstPaise;
    private long totalPaise;
    private Long cogsPaise;
    private Boolean cogsComplete;
    private Instant placedAt;
    private Instant updatedAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();

    protected CustomerOrder() {}

    public CustomerOrder(long userId, String idempotencyKey, Source source, OrderType orderType,
                         LocalDate serviceDate, String address, String note, List<OrderLine> lines,
                         long subtotalPaise, long gstPaise, Instant now) {
        this.userId = userId;
        this.idempotencyKey = idempotencyKey;
        this.source = source;
        this.orderType = orderType;
        this.serviceDate = serviceDate;
        this.address = address;
        this.note = note;
        this.lines.addAll(lines);
        this.subtotalPaise = subtotalPaise;
        this.gstPaise = gstPaise;
        this.totalPaise = subtotalPaise + gstPaise;
        this.placedAt = now;
        this.updatedAt = now;
    }

    public void moveTo(OrderStatus next, Instant now) {
        if (!status.canBecome(next)) {
            throw new BusinessRuleException("An order that is %s cannot become %s.".formatted(status, next));
        }
        status = next;
        updatedAt = now;
    }

    public void recordCost(long paise, boolean complete) {
        cogsPaise = paise;
        cogsComplete = complete;
    }

    public Long getId() { return id; }
    public long getUserId() { return userId; }
    public Source getSource() { return source; }
    public OrderType getOrderType() { return orderType; }
    public OrderStatus getStatus() { return status; }
    public LocalDate getServiceDate() { return serviceDate; }
    public String getAddress() { return address; }
    public String getNote() { return note; }
    public long getSubtotalPaise() { return subtotalPaise; }
    public long getGstPaise() { return gstPaise; }
    public long getTotalPaise() { return totalPaise; }
    public Instant getPlacedAt() { return placedAt; }
    public List<OrderLine> getLines() { return lines; }
}
