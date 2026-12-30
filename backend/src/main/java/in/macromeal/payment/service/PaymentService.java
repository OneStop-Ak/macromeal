package in.macromeal.payment.service;

import in.macromeal.common.error.NotFoundException;
import in.macromeal.payment.api.PaymentApi;
import in.macromeal.payment.repository.Payment;
import in.macromeal.payment.repository.Payment.Status;
import in.macromeal.payment.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

@Service
public class PaymentService implements PaymentApi {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final Clock clock;

    PaymentService(PaymentRepository payments, PaymentGateway gateway, ApplicationEventPublisher events,
                   TransactionTemplate tx, Clock clock) {
        this.payments = payments;
        this.gateway = gateway;
        this.events = events;
        this.tx = tx;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Checkout start(Purpose purpose, long referenceId, long userId, long amountPaise) {
        var payment = payments.findByPurposeAndReferenceId(purpose, referenceId).orElseGet(() ->
                payments.save(new Payment(purpose, referenceId, userId, amountPaise,
                        gateway.createOrder(amountPaise, purpose.name().toLowerCase() + "-" + referenceId),
                        clock.instant())));
        return new Checkout(payment.getId(), gateway.provider(), payment.getGatewayOrderId(),
                payment.getAmountPaise(), gateway.publicKey());
    }

    /** Gateways repeat webhooks, so a second capture of the same payment does nothing. */
    @Transactional
    public void handleWebhook(String body, String signature) {
        gateway.readWebhook(body, signature).ifPresent(c ->
                payments.lockByGatewayOrder(c.gatewayOrderId()).ifPresentOrElse(
                        p -> capture(p, c.gatewayPaymentId(), c.amountPaise()),
                        () -> log.error("captured payment {} matches no order of ours", c.gatewayPaymentId())));
    }

    @Transactional
    public void simulateCapture(long userId, long paymentId) {
        var payment = payments.lockById(paymentId).filter(p -> p.getUserId() == userId)
                .orElseThrow(() -> new NotFoundException("payment", paymentId));
        capture(payment, "fake_pay_" + paymentId, payment.getAmountPaise());
    }

    private void capture(Payment payment, String gatewayPaymentId, long amountPaise) {
        if (payment.getStatus() != Status.CREATED) return;
        if (amountPaise != payment.getAmountPaise()) {
            // Never confirm an order on a partial amount. Someone has to look at this.
            log.error("payment {} captured {} paise, expected {}", payment.getId(), amountPaise, payment.getAmountPaise());
            return;
        }
        payment.capture(gatewayPaymentId, clock.instant());
        events.publishEvent(new PaymentCaptured(payment.getPurpose(), payment.getReferenceId(),
                payment.getUserId(), amountPaise));
    }

    @Override
    @Transactional
    public void refund(Purpose purpose, long referenceId) {
        payments.findByPurposeAndReferenceId(purpose, referenceId)
                .flatMap(p -> payments.lockById(p.getId()))
                .filter(p -> p.getStatus() == Status.CAPTURED)
                .ifPresent(Payment::requestRefund);
    }

    /** One transaction per refund, so one failure does not hold up the rest. Failures stay queued. */
    public void processRefunds() {
        for (var id : payments.idsByStatus(Status.REFUND_PENDING)) {
            try {
                tx.executeWithoutResult(s -> payments.lockById(id)
                        .filter(p -> p.getStatus() == Status.REFUND_PENDING)
                        .ifPresent(p -> {
                            gateway.refund(p.getGatewayPaymentId(), p.getAmountPaise());
                            p.refunded(clock.instant());
                        }));
            } catch (RuntimeException e) {
                log.error("refund of payment {} failed and will be retried", id, e);
            }
        }
    }
}
