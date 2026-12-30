package in.macromeal.payment.service;

import in.macromeal.common.error.BusinessRuleException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/** Development stand-in: no account, no money. Never active in prod. */
@Component
@Profile("!prod")
@ConditionalOnProperty(name = "macromeal.payment.provider", havingValue = "fake")
class FakeGateway implements PaymentGateway {
    @Override public String provider() { return "fake"; }
    @Override public String publicKey() { return "fake"; }
    @Override public String createOrder(long amountPaise, String receipt) { return "fake_order_" + UUID.randomUUID(); }
    @Override public void refund(String gatewayPaymentId, long amountPaise) {}
    @Override public Optional<Capture> readWebhook(String body, String signature) {
        throw new BusinessRuleException("The fake gateway has no webhook.");
    }
}
