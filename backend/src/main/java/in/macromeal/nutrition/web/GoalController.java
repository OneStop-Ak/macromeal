package in.macromeal.nutrition.web;

import in.macromeal.common.error.BusinessRuleException;
import in.macromeal.common.error.NotFoundException;
import in.macromeal.nutrition.domain.GoalCalculator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Nothing entered here is stored. */
@RestController
class GoalController {

    private static final String DISCLAIMER = "General estimate for healthy adults, not medical or dietary advice. "
            + "Speak to a doctor or dietitian first if you are pregnant, unwell or managing a condition.";

    private final boolean enabled;
    private final String signedOffBy;

    GoalController(@Value("${macromeal.goals.enabled}") boolean enabled,
                   @Value("${macromeal.goals.signed-off-by}") String signedOffBy) {
        if (enabled && signedOffBy.isBlank()) {
            throw new IllegalStateException("macromeal.goals needs signed-off-by before it can be enabled");
        }
        this.enabled = enabled;
        this.signedOffBy = signedOffBy;
    }

    @PostMapping("/api/goals/estimate")
    GoalResult estimate(@Valid @RequestBody GoalBody b) {
        if (!enabled) throw new NotFoundException("feature", "macro goals");
        try {
            return new GoalResult(GoalCalculator.estimate(b.sex(), b.age(), b.heightCm(), b.weightKg(),
                    b.activity(), b.goal()), DISCLAIMER, signedOffBy);
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException(e.getMessage());
        }
    }

    record GoalBody(@NotNull GoalCalculator.Sex sex, @Min(18) @Max(65) int age, @Min(130) @Max(220) double heightCm,
                    @Min(35) @Max(200) double weightKg, @NotNull GoalCalculator.Activity activity,
                    @NotNull GoalCalculator.Goal goal) {}
    record GoalResult(GoalCalculator.Estimate daily, String disclaimer, String signedOffBy) {}
}
