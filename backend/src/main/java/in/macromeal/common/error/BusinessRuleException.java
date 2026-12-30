package in.macromeal.common.error;

/** A well-formed request that a business rule refuses. Maps to 422. */
public class BusinessRuleException extends RuntimeException {
    public BusinessRuleException(String message) {
        super(message);
    }
}
