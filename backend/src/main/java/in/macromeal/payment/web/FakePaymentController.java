package in.macromeal.payment.web;

import in.macromeal.common.security.CurrentUser;
import in.macromeal.payment.service.PaymentService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Stands in for the payment sheet during development. Does not exist in prod. */
@RestController
@Profile("!prod")
@ConditionalOnProperty(name = "macromeal.payment.provider", havingValue = "fake")
class FakePaymentController {
    private final PaymentService payments;

    FakePaymentController(PaymentService payments) { this.payments = payments; }

    @PostMapping("/api/payments/{id}/simulate")
    void simulate(Authentication auth, @PathVariable long id) {
        payments.simulateCapture(CurrentUser.id(auth), id);
    }
}
