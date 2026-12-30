package dev.coreledger.ledger.common.error;

import org.springframework.http.HttpStatus;

/** Every business error the API can return. The code is stable so clients can react to it. */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
    INVALID_CALLBACK(HttpStatus.BAD_REQUEST, "Invalid callback signature"),
    INVALID_AMOUNT(HttpStatus.BAD_REQUEST, "Invalid amount"),
    UNSUPPORTED_CURRENCY(HttpStatus.BAD_REQUEST, "Unsupported currency"),
    INVALID_DATE_RANGE(HttpStatus.BAD_REQUEST, "Invalid date range"),
    INVALID_SCHEDULE(HttpStatus.BAD_REQUEST, "Invalid schedule"),
    IDEMPOTENCY_KEY_MISSING(HttpStatus.BAD_REQUEST, "Idempotency key missing"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid credentials"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Invalid refresh token"),
    INVALID_TWO_FACTOR_CODE(HttpStatus.UNAUTHORIZED, "Invalid two-factor code"),
    TWO_FACTOR_CHALLENGE_EXPIRED(HttpStatus.UNAUTHORIZED, "Two-factor sign-in expired"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Not allowed"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Not found"),
    EMAIL_TAKEN(HttpStatus.CONFLICT, "Email already registered"),
    TRANSACTION_NOT_PENDING(HttpStatus.CONFLICT, "Transaction is not pending review"),
    PAYMENT_REQUEST_CLOSED(HttpStatus.CONFLICT, "Payment request is no longer open"),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT, "Concurrent update"),
    LOGIN_LOCKED(HttpStatus.LOCKED, "Too many failed sign-in attempts"),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_CONTENT, "Idempotency key reused"),
    INSUFFICIENT_FUNDS(HttpStatus.UNPROCESSABLE_CONTENT, "Insufficient funds"),
    ACCOUNT_NOT_ACTIVE(HttpStatus.UNPROCESSABLE_CONTENT, "Account is not active"),
    ACCOUNT_NOT_EMPTY(HttpStatus.UNPROCESSABLE_CONTENT, "Account still holds money"),
    ACCOUNT_HAS_PENDING_ACTIVITY(HttpStatus.UNPROCESSABLE_CONTENT, "Account has pending activity"),
    CURRENCY_MISMATCH(HttpStatus.UNPROCESSABLE_CONTENT, "Currency mismatch"),
    SAME_ACCOUNT(HttpStatus.UNPROCESSABLE_CONTENT, "Source and destination are the same"),
    DAILY_LIMIT_EXCEEDED(HttpStatus.UNPROCESSABLE_CONTENT, "Daily limit exceeded"),
    RATE_UNAVAILABLE(HttpStatus.UNPROCESSABLE_CONTENT, "Exchange rate unavailable"),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
    // Not 502 or 503: the web app reads those as "the API itself is still waking up".
    CARD_PAYMENTS_UNAVAILABLE(HttpStatus.FAILED_DEPENDENCY, "Card payments unavailable"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }
}
