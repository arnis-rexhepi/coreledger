package dev.coreledger.ledger.transaction;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.common.money.CurrencyCatalog;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.common.web.PageResponse;
import dev.coreledger.ledger.common.web.Paging;
import dev.coreledger.ledger.exchange.ExchangeRateService;
import dev.coreledger.ledger.idempotency.IdempotencyService.IdempotentResult;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.security.CurrentUser;
import dev.coreledger.ledger.transaction.TransactionDtos.TransactionDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Money endpoints for customers (and staff, for deposits and withdrawals at the counter). */
@Tag(name = "Transactions")
@RestController
@RequestMapping("/api/v1")
public class TransactionController {

    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private final TransactionService transactionService;
    private final TransactionRepository transactions;
    private final AccountRepository accounts;
    private final TransactionViews views;
    private final ExchangeRateService exchangeRates;
    private final CurrencyCatalog currencies;
    private final CurrentUser currentUser;
    private final TransactionAccess access;

    public TransactionController(
            TransactionService transactionService,
            TransactionRepository transactions,
            AccountRepository accounts,
            TransactionViews views,
            ExchangeRateService exchangeRates,
            CurrencyCatalog currencies,
            CurrentUser currentUser,
            TransactionAccess access) {
        this.transactionService = transactionService;
        this.transactions = transactions;
        this.accounts = accounts;
        this.views = views;
        this.exchangeRates = exchangeRates;
        this.currencies = currencies;
        this.currentUser = currentUser;
        this.access = access;
    }

    /** Simulated cash deposit into an account. */
    @Operation(summary = "Deposit cash (simulated)")
    @PostMapping("/deposits")
    public ResponseEntity<TransactionDto> deposit(
            @Parameter(description = "Unique per attempt; reuse it when retrying")
                    @RequestHeader(value = IDEMPOTENCY_HEADER, required = false)
                    String idempotencyKey,
            @Valid @RequestBody TransactionDtos.DepositRequest request) {
        return respond(transactionService.deposit(
                currentUser.require(),
                new Commands.Deposit(request.accountId(), request.amount(), request.description(), idempotencyKey)));
    }

    /** Simulated cash withdrawal from an account. */
    @Operation(summary = "Withdraw cash (simulated)")
    @PostMapping("/withdrawals")
    public ResponseEntity<TransactionDto> withdraw(
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody TransactionDtos.WithdrawalRequest request) {
        return respond(transactionService.withdraw(
                currentUser.require(),
                new Commands.Withdrawal(request.accountId(), request.amount(), request.description(), idempotencyKey)));
    }

    /** Sends money to any customer account in the same currency. */
    @Operation(summary = "Send money to another account")
    @PostMapping("/transfers")
    public ResponseEntity<TransactionDto> transfer(
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody TransactionDtos.TransferRequest request) {
        return respond(transactionService.transfer(
                currentUser.require(),
                new Commands.Transfer(
                        request.sourceAccountId(),
                        request.destinationAccountNumber(),
                        request.amount(),
                        request.description(),
                        idempotencyKey)));
    }

    /** Moves money between two of your own accounts in different currencies. */
    @Operation(summary = "Exchange between your own accounts")
    @PostMapping("/exchanges")
    public ResponseEntity<TransactionDto> exchange(
            @RequestHeader(value = IDEMPOTENCY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody TransactionDtos.ExchangeRequest request) {
        return respond(transactionService.exchange(
                currentUser.require(),
                new Commands.Exchange(
                        request.sourceAccountId(), request.destinationAccountId(), request.amount(), idempotencyKey)));
    }

    /** One transaction, if one of the user's accounts is involved. */
    @Operation(summary = "Get a transaction")
    @GetMapping("/transactions/{id}")
    @Transactional(readOnly = true)
    public TransactionDto get(@PathVariable UUID id) {
        return access.visibleTo(id, currentUser.require());
    }

    /** All transactions touching any of the user's accounts, newest first. */
    @Operation(summary = "List my transactions")
    @GetMapping("/transactions")
    @Transactional(readOnly = true)
    public PageResponse<TransactionDto> list(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        AuthenticatedUser user = currentUser.require();
        List<UUID> accountIds = accounts.findByCustomerIdOrderByCreatedAtAscIdAsc(user.id()).stream()
                .map(Account::getId)
                .toList();
        if (accountIds.isEmpty()) {
            return new PageResponse<>(List.of(), 0, size, 0, 0);
        }
        Page<LedgerTransaction> result = transactions.findInvolving(
                accountIds, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResponse<>(
                views.transactions(result.getContent()),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    /** Supported currencies. */
    @Operation(summary = "List supported currencies")
    @GetMapping("/currencies")
    public List<CurrencyCatalog.SupportedCurrency> currencies() {
        return currencies.all();
    }

    /** Stored exchange rates. */
    @Operation(summary = "List exchange rates")
    @GetMapping("/exchange-rates")
    public List<ExchangeRateService.Rate> rates() {
        return exchangeRates.allRates();
    }

    /** Shows what an exchange would give, without moving money. */
    @Operation(summary = "Preview a currency exchange")
    @GetMapping("/exchange-rates/quote")
    public QuoteDto quote(@RequestParam String from, @RequestParam String to, @RequestParam String amount) {
        Money source = Money.parsePositive(amount, currencies.require(from));
        ExchangeRateService.Quote quote = exchangeRates.quote(source, currencies.require(to));
        return new QuoteDto(
                MoneyDto.of(quote.source()),
                MoneyDto.of(quote.target()),
                quote.rate().toPlainString());
    }

    /** Result of an exchange preview. */
    public record QuoteDto(MoneyDto source, MoneyDto target, String rate) {}

    // 201 for a new transaction; 200 plus a marker header when an earlier result is replayed.
    private ResponseEntity<TransactionDto> respond(IdempotentResult result) {
        TransactionDto body = views.transaction(result.transaction());
        if (result.replayed()) {
            return ResponseEntity.ok().header(REPLAYED_HEADER, "true").body(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }
}
