package se.havochvatten.symphony.exception;

/**
 * Checked application exception. Should only be used when we want to process the results with a try catch at the
 * client. The transactional beans name it in rollbackOn, so it rolls back their transaction.
 */
public class SymphonyStandardAppException extends Exception {
    private static final long serialVersionUID = 1L;

    private final SymphonyModelErrorCode errorCode;

    public SymphonyStandardAppException(SymphonyModelErrorCode errorCode) {
        super();
        this.errorCode = errorCode;
    }

    public SymphonyStandardAppException(SymphonyModelErrorCode errorCode, Throwable cause) {
        super(cause);
        this.errorCode = errorCode;
    }

    public SymphonyStandardAppException(SymphonyModelErrorCode errorCode, String detailMessage) {
        super(detailMessage);
        this.errorCode = errorCode;
    }

    public SymphonyStandardAppException(SymphonyModelErrorCode errorCode, Throwable cause,
										String detailMessage) {
        super(detailMessage, cause);
        this.errorCode = errorCode;
    }

    public SymphonyModelErrorCode getErrorCode() {
        return errorCode;
    }
}
