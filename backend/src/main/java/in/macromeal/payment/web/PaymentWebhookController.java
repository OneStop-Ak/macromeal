package in.macromeal.payment.web;

import in.macromeal.payment.service.PaymentService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** Unauthenticated by design: the signature over the exact body is the authentication. */
@RestController
class PaymentWebhookController {
    private final PaymentService payments;

    PaymentWebhookController(PaymentService payments) { this.payments = payments; }

    @PostMapping("/api/payments/webhook")
    void webhook(@RequestBody byte[] body,
                 @RequestHeader(name = "X-Razorpay-Signature", required = false) String signature) {
        payments.handleWebhook(new String(body, StandardCharsets.UTF_8), signature);
    }
}
