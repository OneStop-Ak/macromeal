package in.macromeal.subscription.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/** Hourly from 8 to 11 pm for the next day, so a late top-up still gets tomorrow's meal. */
@Component
@ConditionalOnProperty("macromeal.jobs.enabled")
class SubscriptionJob {
    private final SubscriptionService subscriptions;
    private final Clock clock;

    SubscriptionJob(SubscriptionService subscriptions, Clock clock) {
        this.subscriptions = subscriptions;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 20-23 * * *", zone = "Asia/Kolkata")
    void run() { subscriptions.placeOrdersFor(LocalDate.now(clock).plusDays(1)); }
}
