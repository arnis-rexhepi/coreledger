package dev.coreledger.ledger.statement;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.transaction.ActivityRow;
import dev.coreledger.ledger.transaction.LedgerEntry;
import dev.coreledger.ledger.transaction.LedgerEntryRepository;
import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import dev.coreledger.ledger.transaction.TransactionViews;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds account statements for a date range and renders them as PDF or CSV. */
@Service
public class StatementService {

    /** Longest range for one statement, to keep files and queries reasonable. */
    static final int MAX_DAYS = 366;

    private final AccountService accountService;
    private final LedgerEntryRepository entries;
    private final TransactionViews views;
    private final UserRepository users;
    private final AuditService audit;
    private final PdfStatementRenderer pdfRenderer;
    private final CsvStatementRenderer csvRenderer;
    private final ZoneId bankZone;
    private final Clock clock;

    public StatementService(
            AccountService accountService,
            LedgerEntryRepository entries,
            TransactionViews views,
            UserRepository users,
            AuditService audit,
            PdfStatementRenderer pdfRenderer,
            CsvStatementRenderer csvRenderer,
            CoreLedgerProperties properties,
            Clock clock) {
        this.accountService = accountService;
        this.entries = entries;
        this.views = views;
        this.users = users;
        this.audit = audit;
        this.pdfRenderer = pdfRenderer;
        this.csvRenderer = csvRenderer;
        this.bankZone = properties.bankZone();
        this.clock = clock;
    }

    /** Builds the statement for whole days {@code from}..{@code to} (both included) in the bank's time zone. */
    @Transactional
    public RenderedStatement generate(
            AuthenticatedUser user, UUID accountId, LocalDate from, LocalDate to, StatementFormat format) {
        Account account = accountService.requireAccessible(user, accountId);
        LocalDate today = LocalDate.now(clock.withZone(bankZone));
        if (from.isAfter(to)) {
            throw new ApiException(ErrorCode.INVALID_DATE_RANGE, "The start date must be before the end date");
        }
        if (ChronoUnit.DAYS.between(from, to) >= MAX_DAYS) {
            throw new ApiException(ErrorCode.INVALID_DATE_RANGE, "A statement can cover at most one year");
        }
        if (from.isAfter(today)) {
            throw new ApiException(ErrorCode.INVALID_DATE_RANGE, "The start date can't be in the future");
        }

        Statement statement = build(account, from, to);
        byte[] content = switch (format) {
            case PDF -> pdfRenderer.render(statement);
            case CSV -> csvRenderer.render(statement);
        };
        audit.record(
                AuditAction.STATEMENT_DOWNLOADED,
                "ACCOUNT",
                account.getId(),
                Map.of("from", from.toString(), "to", to.toString(), "format", format.name()));
        String fileName = "coreledger-%s-%s-to-%s.%s"
                .formatted(account.getAccountNumber(), from, to, format.name().toLowerCase());
        return new RenderedStatement(fileName, format, content);
    }

    Statement build(Account account, LocalDate from, LocalDate to) {
        Instant start = from.atStartOfDay(bankZone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(bankZone).toInstant();
        String currency = account.getCurrency();

        long opening = entries.findFirstByAccountIdAndCreatedAtLessThanOrderByIdDesc(account.getId(), start)
                .map(LedgerEntry::getBalanceAfterMinor)
                .orElse(0L);
        List<ActivityRow> rows = entries.findActivityBetween(account.getId(), start, end);
        List<ActivityDto> lines = views.activity(account.getId(), rows);
        long in = 0;
        long out = 0;
        long closing = opening;
        for (ActivityRow row : rows) {
            if (row.amountMinor() > 0) {
                in += row.amountMinor();
            } else {
                out -= row.amountMinor();
            }
            closing = row.balanceAfterMinor();
        }
        String holder =
                users.findById(account.getCustomerId()).map(User::getFullName).orElse("");
        return new Statement(
                holder,
                account.getName(),
                account.getAccountNumber(),
                currency,
                from,
                to,
                bankZone,
                Money.ofMinor(opening, currency),
                Money.ofMinor(closing, currency),
                Money.ofMinor(in, currency),
                Money.ofMinor(out, currency),
                lines,
                clock.instant());
    }

    /** A finished statement file. */
    public record RenderedStatement(String fileName, StatementFormat format, byte[] content) {}
}
