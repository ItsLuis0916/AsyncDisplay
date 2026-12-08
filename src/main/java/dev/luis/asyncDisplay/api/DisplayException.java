package dev.luis.asyncDisplay.api;

public final class DisplayException extends RuntimeException {

    public enum Reason {
        BAD_NAME,
        EXISTS,
        MISSING,
        INVALID_VALUE,
        CONFLICT,
        FAILED
    }

    private final Reason reason;
    private final String detail;

    public DisplayException(Reason reason, String detail) {
        super(reason + (detail == null || detail.isEmpty() ? "" : ": " + detail));
        this.reason = reason;
        this.detail = detail == null ? "" : detail;
    }

    public Reason reason() {
        return reason;
    }

    /**
     * The object name, or for {@link Reason#INVALID_VALUE} the rejected key and value.
     */
    public String detail() {
        return detail;
    }
}
