package in.macromeal.payment.api;

public interface PaymentApi {

    /** Starts a payment, or returns the existing one for the same purpose and reference. */
    Checkout start(Purpose purpose, long referenceId, long userId, long amountPaise);

    /** Queues a full refund if money was taken. The refund itself runs in the background. */
    void refund(Purpose purpose, long referenceId);

    enum Purpose { ORDER, WALLET_TOPUP }

    /** What the browser needs to open the payment sheet. */
    record Checkout(long paymentId, String provider, String gatewayOrderId, long amountPaise, String publicKey) {}

    /** Published in the same transaction that records the capture. */
    record PaymentCaptured(Purpose purpose, long referenceId, long userId, long amountPaise) {}
}
