package in.macromeal.ordering.domain;

/** Tax on a paise amount, rounded half up to the paisa. */
public final class Gst {
    private Gst() {}

    public static long on(long paise, int basisPoints) {
        return Math.floorDiv(Math.addExact(Math.multiplyExact(paise, (long) basisPoints), 5_000L), 10_000L);
    }
}
