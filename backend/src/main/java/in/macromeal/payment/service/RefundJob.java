package in.macromeal.payment.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty("macromeal.jobs.enabled")
class RefundJob {
    private final PaymentService payments;

    RefundJob(PaymentService payments) { this.payments = payments; }

    @Scheduled(fixedDelayString = "PT2M")
    void run() { payments.processRefunds(); }
}
