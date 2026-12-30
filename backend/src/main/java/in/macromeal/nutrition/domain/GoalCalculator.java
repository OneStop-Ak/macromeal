package in.macromeal.nutrition.domain;

/**
 * Daily intake ranges from the Mifflin-St Jeor equation. Pure arithmetic.
 *
 * <p>Every constant here is a proposal for the consulting nutritionist to
 * confirm before the feature is switched on. Output is always a range, never a
 * single prescribed number.
 */
public final class GoalCalculator {
    private GoalCalculator() {}

    public enum Sex { MALE, FEMALE }
    public enum Goal { CUT, MAINTAIN, BUILD }

    public enum Activity {
        SEDENTARY(1.2), LIGHT(1.375), MODERATE(1.55), HEAVY(1.725);
        private final double factor;
        Activity(double factor) { this.factor = factor; }
    }

    private static final double UNDERWEIGHT_BMI = 18.5;

    public static Estimate estimate(Sex sex, int age, double heightCm, double weightKg, Activity activity, Goal goal) {
        var metres = heightCm / 100;
        if (goal == Goal.CUT && weightKg / (metres * metres) < UNDERWEIGHT_BMI) {
            throw new IllegalArgumentException("A weight-loss range is not offered at this height and weight. Please speak to a dietitian.");
        }
        var resting = 10 * weightKg + 6.25 * heightCm - 5 * age + (sex == Sex.MALE ? 5 : -161);
        var maintenance = resting * activity.factor;
        var kcal = switch (goal) {
            case CUT -> new Range(maintenance * 0.80, maintenance * 0.90);
            case MAINTAIN -> new Range(maintenance * 0.95, maintenance * 1.05);
            case BUILD -> new Range(maintenance * 1.05, maintenance * 1.15);
        };
        double floor = sex == Sex.MALE ? 1500 : 1200;
        kcal = new Range(Math.max(kcal.low, floor), Math.max(kcal.high, floor));

        var protein = goal == Goal.MAINTAIN ? new Range(1.2 * weightKg, 1.6 * weightKg)
                                            : new Range(1.6 * weightKg, 2.2 * weightKg);
        var fat = new Range(kcal.low * 0.20 / 9, kcal.high * 0.30 / 9);
        // Whatever energy the middle of the protein and fat ranges leaves over.
        var spoken = 4 * protein.middle() + 9 * fat.middle();
        var carbohydrate = new Range(Math.max(0, kcal.low - spoken) / 4, Math.max(0, kcal.high - spoken) / 4);
        return new Estimate(kcal.rounded(50), protein.rounded(5), carbohydrate.rounded(5), fat.rounded(5));
    }

    public record Range(double low, double high) {
        double middle() { return (low + high) / 2; }
        Range rounded(int step) {
            return new Range(Math.round(low / step) * (double) step, Math.round(high / step) * (double) step);
        }
    }

    public record Estimate(Range energyKcal, Range proteinG, Range carbohydrateG, Range fatG) {}
}
