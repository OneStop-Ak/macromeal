package in.macromeal.ordering.domain;

/** The kitchen's one-way path. Cancelling is allowed only until cooking starts. */
public enum OrderStatus {
    PENDING_PAYMENT, CONFIRMED, PREPARING, READY, COMPLETED, CANCELLED;

    public boolean canBecome(OrderStatus next) {
        return switch (this) {
            case PENDING_PAYMENT -> next == CONFIRMED || next == CANCELLED;
            case CONFIRMED -> next == PREPARING || next == CANCELLED;
            case PREPARING -> next == READY;
            case READY -> next == COMPLETED;
            case COMPLETED, CANCELLED -> false;
        };
    }
}
