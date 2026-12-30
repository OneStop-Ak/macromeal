package in.macromeal.subscription.web;

import in.macromeal.common.security.CurrentUser;
import in.macromeal.ordering.api.OrderType;
import in.macromeal.payment.api.PaymentApi.Checkout;
import in.macromeal.subscription.service.SubscriptionService;
import in.macromeal.subscription.service.SubscriptionService.NewSubscription;
import in.macromeal.subscription.service.SubscriptionService.SubscriptionView;
import in.macromeal.subscription.service.WalletService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api")
class SubscriptionController {

    private final SubscriptionService subscriptions;
    private final WalletService wallet;

    SubscriptionController(SubscriptionService subscriptions, WalletService wallet) {
        this.subscriptions = subscriptions;
        this.wallet = wallet;
    }

    @GetMapping("/wallet")
    WalletService.Wallet wallet(Authentication auth) { return wallet.wallet(CurrentUser.id(auth)); }

    @PostMapping("/wallet/topups")
    Checkout topUp(Authentication auth, @Valid @RequestBody TopUp b) {
        return wallet.topUp(CurrentUser.id(auth), b.amountPaise());
    }

    @GetMapping("/subscriptions")
    List<SubscriptionView> mine(Authentication auth) { return subscriptions.mine(CurrentUser.id(auth)); }

    @PostMapping("/subscriptions")
    List<SubscriptionView> create(Authentication auth, @Valid @RequestBody NewBody b) {
        return subscriptions.create(CurrentUser.id(auth), new NewSubscription(b.menuItemId(), b.quantity(), b.days(),
                b.type(), b.address(), b.startDate()));
    }

    @PostMapping("/subscriptions/{id}/status")
    List<SubscriptionView> status(Authentication auth, @PathVariable long id, @Valid @RequestBody StatusBody b) {
        return subscriptions.changeStatus(CurrentUser.id(auth), id, b.status());
    }

    @PostMapping("/subscriptions/{id}/skips")
    List<SubscriptionView> skip(Authentication auth, @PathVariable long id, @Valid @RequestBody SkipBody b) {
        return subscriptions.skip(CurrentUser.id(auth), id, b.date());
    }

    /** 100 to 10,000 rupees at a time. */
    record TopUp(@Min(10_000) @Max(1_000_000) long amountPaise) {}
    record NewBody(@Min(1) long menuItemId, @Min(1) @Max(10) int quantity, @NotEmpty Set<@NotNull DayOfWeek> days,
                   @NotNull OrderType type, @Size(max = 500) String address, @NotNull LocalDate startDate) {}
    record StatusBody(@NotNull SubscriptionService.Status status) {}
    record SkipBody(@NotNull LocalDate date) {}
}
