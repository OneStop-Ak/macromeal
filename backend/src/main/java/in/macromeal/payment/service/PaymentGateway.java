package in.macromeal.payment.service;

import java.util.Optional;

/** Port for the payment provider. */
public interface PaymentGateway {

    String provider();

    /** Safe to show in the browser. */
    String publicKey();

    /** @return the gateway's order id */
    String createOrder(long amountPaise, String receipt);

    /** Refunds in full. */
    void refund(String gatewayPaymentId, long amountPaise);

    /**
     * Checks the signature, then reads the event.
     *
     * @return empty for events that are not a capture
     * @throws in.macromeal.common.error.BusinessRuleException when the signature is wrong
     */
    Optional<Capture> readWebhook(String body, String signature);

    record Capture(String gatewayOrderId, String gatewayPaymentId, long amountPaise) {}
}
