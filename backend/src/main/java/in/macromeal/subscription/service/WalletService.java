package in.macromeal.subscription.service;

import in.macromeal.ordering.api.OrderingApi.PrepaidOrderCancelled;
import in.macromeal.payment.api.PaymentApi;
import in.macromeal.payment.api.PaymentApi.Checkout;
import in.macromeal.payment.api.PaymentApi.PaymentCaptured;
import in.macromeal.payment.api.PaymentApi.Purpose;
import in.macromeal.subscription.repository.WalletRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/** Closed wallet: money goes in through the gateway and is spent only on our meals. */
@Service
@Transactional
public class WalletService {

    private final WalletRepository wallets;
    private final PaymentApi payments;
    private final Clock clock;

    WalletService(WalletRepository wallets, PaymentApi payments, Clock clock) {
        this.wallets = wallets;
        this.payments = payments;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Wallet wallet(long userId) {
        return new Wallet(wallets.balance(userId), wallets.entries(userId));
    }

    public Checkout topUp(long userId, long amountPaise) {
        var id = wallets.createTopup(userId, amountPaise, clock.instant());
        return payments.start(Purpose.WALLET_TOPUP, id, userId, amountPaise);
    }

    @EventListener
    public void onPaid(PaymentCaptured e) {
        if (e.purpose() == Purpose.WALLET_TOPUP) {
            credit(e.userId(), "TOPUP", e.amountPaise(), "topup:" + e.referenceId());
        }
    }

    @EventListener
    public void onMealCancelled(PrepaidOrderCancelled e) {
        credit(e.userId(), "REFUND", e.totalPaise(), "refund:order:" + e.orderId());
    }

    private void credit(long userId, String kind, long amountPaise, String reference) {
        var balance = wallets.lockBalance(userId);
        if (wallets.isBooked(reference)) return;
        wallets.book(userId, kind, amountPaise, balance + amountPaise, reference, clock.instant());
    }

    /** Locks the wallet, so the balance checked is the balance spent. */
    long lockBalance(long userId) { return wallets.lockBalance(userId); }

    void debitLocked(long userId, long balance, long amountPaise, String reference) {
        wallets.book(userId, "MEAL", -amountPaise, balance - amountPaise, reference, clock.instant());
    }

    public record Wallet(long balancePaise, List<WalletRepository.Entry> entries) {}
}
