package dev.coreledger.ledger.schedule;

import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A transfer that runs on a future date, once or repeatedly. */
@Entity
@Table(name = "scheduled_transfers")
public class ScheduledTransfer extends BaseEntity {

    @Column(nullable = false)
    private UUID customerId;

    @Column(nullable = false)
    private UUID sourceAccountId;

    @Column(nullable = false)
    private UUID destinationAccountId;

    @Column(nullable = false)
    private long amountMinor;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(nullable = false, columnDefinition = "char(3)")
    private String currency;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Frequency frequency;

    @Column(nullable = false)
    private LocalDate startDate;

    private LocalDate endDate;

    private LocalDate nextRunDate;

    /** How many occurrences have been handled so far, whether they ran or were skipped after a failure. */
    @Column(name = "runs_completed", nullable = false)
    private int occurrencesHandled;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ScheduleStatus status;

    private Instant lastRunAt;

    private UUID lastTransactionId;

    private String lastFailureReason;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected ScheduledTransfer() {}

    public static ScheduledTransfer create(
            UUID customerId,
            UUID sourceAccountId,
            UUID destinationAccountId,
            Money amount,
            String description,
            Frequency frequency,
            LocalDate startDate,
            LocalDate endDate,
            Instant now) {
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new ApiException(ErrorCode.INVALID_SCHEDULE, "The end date must be on or after the start date");
        }
        ScheduledTransfer schedule = new ScheduledTransfer();
        schedule.customerId = customerId;
        schedule.sourceAccountId = sourceAccountId;
        schedule.destinationAccountId = destinationAccountId;
        schedule.amountMinor = amount.minorUnits();
        schedule.currency = amount.currencyCode();
        schedule.description = description == null || description.isBlank() ? null : description.trim();
        schedule.frequency = frequency;
        schedule.startDate = startDate;
        schedule.endDate = frequency == Frequency.ONCE ? null : endDate;
        schedule.nextRunDate = startDate;
        schedule.status = ScheduleStatus.ACTIVE;
        schedule.createdAt = now;
        schedule.updatedAt = now;
        return schedule;
    }

    /** The current occurrence ran: remember it and move on to the next date. */
    public void recordRun(UUID transactionId, Instant now) {
        lastTransactionId = transactionId;
        lastFailureReason = null;
        lastRunAt = now;
        advance(now);
    }

    /** The current occurrence failed: remember why, skip it and move on to the next date. */
    public void recordFailure(String reason, Instant now) {
        lastFailureReason = reason;
        lastRunAt = now;
        advance(now);
    }

    public void cancel(Instant now) {
        if (status != ScheduleStatus.ACTIVE) {
            throw new ApiException(ErrorCode.INVALID_SCHEDULE, "This scheduled transfer is no longer active");
        }
        status = ScheduleStatus.CANCELLED;
        nextRunDate = null;
        updatedAt = now;
    }

    /** A stable key per occurrence, so the same run can never move money twice. */
    public String idempotencyKey() {
        return "schedule:%s:%d".formatted(getId(), occurrencesHandled);
    }

    private void advance(Instant now) {
        occurrencesHandled++;
        LocalDate next = frequency.occurrence(startDate, occurrencesHandled);
        boolean finished = frequency == Frequency.ONCE || (endDate != null && next.isAfter(endDate));
        if (finished) {
            status = ScheduleStatus.COMPLETED;
            nextRunDate = null;
        } else {
            nextRunDate = next;
        }
        updatedAt = now;
    }

    public Money amount() {
        return Money.ofMinor(amountMinor, currency);
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getSourceAccountId() {
        return sourceAccountId;
    }

    public UUID getDestinationAccountId() {
        return destinationAccountId;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDescription() {
        return description;
    }

    public Frequency getFrequency() {
        return frequency;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public LocalDate getNextRunDate() {
        return nextRunDate;
    }

    public int getOccurrencesHandled() {
        return occurrencesHandled;
    }

    public ScheduleStatus getStatus() {
        return status;
    }

    public Instant getLastRunAt() {
        return lastRunAt;
    }

    public UUID getLastTransactionId() {
        return lastTransactionId;
    }

    public String getLastFailureReason() {
        return lastFailureReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
