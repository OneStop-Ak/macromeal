package in.macromeal.ordering;

import in.macromeal.ordering.domain.Gst;
import in.macromeal.ordering.domain.OrderStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GstTest {
    @Test
    void roundsHalfUpToThePaisa() {
        assertThat(Gst.on(29900, 500)).isEqualTo(1495);
        assertThat(Gst.on(10, 500)).isEqualTo(1);     // 0.5 paise
        assertThat(Gst.on(9, 500)).isZero();          // 0.45 paise
    }

    @Test
    void cookingIsThePointOfNoReturn() {
        assertThat(OrderStatus.CONFIRMED.canBecome(OrderStatus.CANCELLED)).isTrue();
        assertThat(OrderStatus.PREPARING.canBecome(OrderStatus.CANCELLED)).isFalse();
        assertThat(OrderStatus.CONFIRMED.canBecome(OrderStatus.COMPLETED)).isFalse();
    }
}
