package in.macromeal.ordering.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty("macromeal.jobs.enabled")
class UnpaidOrderJob {
    private final OrderService orders;

    UnpaidOrderJob(OrderService orders) { this.orders = orders; }

    @Scheduled(fixedDelayString = "PT5M")
    void run() { orders.expireUnpaid(); }
}
