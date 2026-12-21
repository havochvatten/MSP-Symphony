package se.havochvatten.symphony.exception;

/**
 * Thrown when a call into a serialised bean could not get the bean's lock in time. The exception mapper turns it
 * into a 500, as WildFly's concurrent access timeout is today.
 */
public class SerializedAccessTimeoutException extends RuntimeException {
    public SerializedAccessTimeoutException(String message) {
        super(message);
    }

    public SerializedAccessTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
