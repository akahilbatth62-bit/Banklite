package ca.banklite.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for expected business errors. Each one carries an HTTP status and a stable,
 * machine-readable code (e.g. INSUFFICIENT_FUNDS) that the frontend and tests can rely on,
 * independent of the human-readable message.
 */
public abstract class BankingException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected BankingException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }
}
