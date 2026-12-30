package dev.coreledger.ledger.account;

import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.common.web.PageResponse;
import dev.coreledger.ledger.common.web.Paging;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.security.CurrentUser;
import dev.coreledger.ledger.transaction.ActivityRow;
import dev.coreledger.ledger.transaction.LedgerEntryRepository;
import dev.coreledger.ledger.transaction.TransactionDtos.ActivityDto;
import dev.coreledger.ledger.transaction.TransactionDtos.BalancePoint;
import dev.coreledger.ledger.transaction.TransactionType;
import dev.coreledger.ledger.transaction.TransactionViews;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in customer's accounts. */
@Tag(name = "Accounts")
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;
    private final LedgerEntryRepository entries;
    private final TransactionViews views;
    private final CurrentUser currentUser;
    private final ZoneId bankZone;
    private final Clock clock;

    public AccountController(
            AccountService accountService,
            LedgerEntryRepository entries,
            TransactionViews views,
            CurrentUser currentUser,
            CoreLedgerProperties properties,
            Clock clock) {
        this.accountService = accountService;
        this.entries = entries;
        this.views = views;
        this.currentUser = currentUser;
        this.bankZone = properties.bankZone();
        this.clock = clock;
    }

    /** Lists the customer's accounts. */
    @Operation(summary = "List my accounts")
    @GetMapping
    public List<AccountDto> list() {
        return accountService.listForCustomer(currentUser.require().id());
    }

    /** Opens a new account in any supported currency. */
    @Operation(summary = "Open a new account")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDto open(@Valid @RequestBody AccountRequests.Open request) {
        return accountService.open(currentUser.require().id(), request);
    }

    /** One account with its balance and remaining daily limit. */
    @Operation(summary = "Get an account")
    @GetMapping("/{id}")
    public AccountDto get(@PathVariable UUID id) {
        return accountService.get(currentUser.require(), id);
    }

    /** The account's ledger lines, newest first. */
    @Operation(summary = "Account history")
    @GetMapping("/{id}/activity")
    @Transactional(readOnly = true)
    public PageResponse<ActivityDto> activity(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @Parameter(description = "Text to find in the description or the other side's name or account number")
                    @RequestParam(defaultValue = "")
                    String q,
            @RequestParam(defaultValue = "ALL") ActivityDirection direction,
            @RequestParam(required = false) @Nullable TransactionType type) {
        Account account = accountService.requireAccessible(currentUser.require(), id);
        Pageable pageable = Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
        String search = q.strip().toLowerCase(Locale.ROOT);
        if (search.length() > MAX_SEARCH_LENGTH) {
            search = search.substring(0, MAX_SEARCH_LENGTH);
        }
        Page<ActivityRow> rows = search.isEmpty() && direction == ActivityDirection.ALL && type == null
                ? entries.findActivity(account.getId(), pageable)
                : entries.searchActivity(
                        account.getId(),
                        likePattern(search),
                        direction.name(),
                        type == null ? List.of(TransactionType.values()) : List.of(type),
                        pageable);
        return new PageResponse<>(
                views.activity(account.getId(), rows.getContent()),
                rows.getNumber(),
                rows.getSize(),
                rows.getTotalElements(),
                rows.getTotalPages());
    }

    /** Closing balance for each of the last {@code days} days, for a chart. Days without activity repeat the previous balance. */
    @Operation(summary = "Daily balance history")
    @GetMapping("/{id}/balance-history")
    @Transactional(readOnly = true)
    public List<BalancePoint> balanceHistory(@PathVariable UUID id, @RequestParam(defaultValue = "30") int days) {
        AuthenticatedUser user = currentUser.require();
        Account account = accountService.requireAccessible(user, id);
        int range = Math.clamp(days, 7, 365);
        LocalDate today = LocalDate.now(clock.withZone(bankZone));
        LocalDate firstDay = today.minusDays(range - 1L);
        Instant from = firstDay.atStartOfDay(bankZone).toInstant();

        long opening = entries.findFirstByAccountIdAndCreatedAtLessThanOrderByIdDesc(account.getId(), from)
                .map(entry -> entry.getBalanceAfterMinor())
                .orElse(0L);
        Map<LocalDate, Long> closing = new TreeMap<>();
        for (Object[] row : entries.dailyClosingBalances(account.getId(), from, bankZone.getId())) {
            closing.put((LocalDate) row[0], ((Number) row[1]).longValue());
        }
        List<BalancePoint> points = new ArrayList<>(range);
        long balance = opening;
        for (LocalDate day = firstDay; !day.isAfter(today); day = day.plusDays(1)) {
            balance = closing.getOrDefault(day, balance);
            points.add(new BalancePoint(day.toString(), MoneyDto.ofMinor(balance, account.getCurrency())));
        }
        return points;
    }

    /** Checks an account number before sending money and shows the holder's shortened name. */
    @Operation(summary = "Look up a recipient by account number")
    @GetMapping("/lookup")
    public AccountLookupDto lookup(@RequestParam String number) {
        currentUser.require();
        return accountService.lookup(number);
    }

    /** Which way money moved, seen from the account. */
    public enum ActivityDirection {
        ALL,
        IN,
        OUT
    }

    private static final int MAX_SEARCH_LENGTH = 100;

    // "%" and "_" typed by the user are matched literally, not as wildcards.
    private static String likePattern(String search) {
        String escaped = search.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }
}
