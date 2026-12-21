package se.havochvatten.symphony.exception;

// Unchecked exception: it rolls back the transaction it is thrown in

public class SymphonyStandardSystemException extends RuntimeException {
    private final SymphonyModelErrorCode errorCode;

    public SymphonyStandardSystemException(SymphonyModelErrorCode errorCode) {
        super(errorCode.getErrorMessage());
        this.errorCode = errorCode;
    }

    public SymphonyStandardSystemException(SymphonyModelErrorCode errorCode, Exception cause) {
        super(cause);
        this.errorCode = errorCode;
    }

    public SymphonyStandardSystemException(SymphonyModelErrorCode errorCode, Exception cause,
										   String detailedMessage) {
        super(detailedMessage, cause);
        this.errorCode = errorCode;
    }

    //	@Override
    public SymphonyModelErrorCode getErrorCode() {
        return errorCode;
    }
}
