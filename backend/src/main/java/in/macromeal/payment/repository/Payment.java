package in.macromeal.payment.repository;

import in.macromeal.payment.api.PaymentApi.Purpose;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.time.Instant;

@Entity
public class Payment {

    public enum Status { CREATED, CAPTURED, REFUND_PENDING, REFUNDED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private Purpose purpose;
    private long referenceId;
    private long userId;
    private long amountPaise;
    @Enumerated(EnumType.STRING)
    private Status status = Status.CREATED;
    private String gatewayOrderId;
    private String gatewayPaymentId;
    private Instant createdAt;
    private Instant capturedAt;
    private Instant refundedAt;

    protected Payment() {}

    public Payment(Purpose purpose, long referenceId, long userId, long amountPaise, String gatewayOrderId, Instant now) {
        this.purpose = purpose;
        this.referenceId = referenceId;
        this.userId = userId;
        this.amountPaise = amountPaise;
        this.gatewayOrderId = gatewayOrderId;
        this.createdAt = now;
    }

    public void capture(String gatewayPaymentId, Instant now) {
        this.gatewayPaymentId = gatewayPaymentId;
        this.capturedAt = now;
        this.status = Status.CAPTURED;
    }

    public void requestRefund() { status = Status.REFUND_PENDING; }

    public void refunded(Instant now) {
        status = Status.REFUNDED;
        refundedAt = now;
    }

    public Long getId() { return id; }
    public Purpose getPurpose() { return purpose; }
    public long getReferenceId() { return referenceId; }
    public long getUserId() { return userId; }
    public long getAmountPaise() { return amountPaise; }
    public Status getStatus() { return status; }
    public String getGatewayOrderId() { return gatewayOrderId; }
    public String getGatewayPaymentId() { return gatewayPaymentId; }
}
