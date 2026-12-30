package in.macromeal.common.error;

/** The requested thing does not exist, or the caller may not know that it does. Maps to 404. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String what, Object key) {
        super(what + " not found: " + key);
    }
}
