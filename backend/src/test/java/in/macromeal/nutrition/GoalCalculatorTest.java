package in.macromeal.nutrition;

import in.macromeal.nutrition.domain.GoalCalculator;
import in.macromeal.nutrition.domain.GoalCalculator.Activity;
import in.macromeal.nutrition.domain.GoalCalculator.Goal;
import in.macromeal.nutrition.domain.GoalCalculator.Range;
import in.macromeal.nutrition.domain.GoalCalculator.Sex;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GoalCalculatorTest {

    @Test
    void matchesAHandCalculatedExample() {
        // 80 kg, 180 cm, 30 y man: 800 + 1125 - 150 + 5 = 1780 resting; x 1.55 = 2759
        var e = GoalCalculator.estimate(Sex.MALE, 30, 180, 80, Activity.MODERATE, Goal.MAINTAIN);
        assertThat(e.energyKcal()).isEqualTo(new Range(2600, 2900));
        assertThat(e.proteinG()).isEqualTo(new Range(95, 130));
    }

    @Test
    void neverGoesBelowTheFloorAndRefusesACutWhenUnderweight() {
        var e = GoalCalculator.estimate(Sex.FEMALE, 60, 150, 45, Activity.SEDENTARY, Goal.CUT);
        assertThat(e.energyKcal().low()).isEqualTo(1200);
        assertThatThrownBy(() -> GoalCalculator.estimate(Sex.FEMALE, 25, 170, 45, Activity.LIGHT, Goal.CUT))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
