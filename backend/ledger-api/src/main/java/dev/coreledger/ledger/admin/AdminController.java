package dev.coreledger.ledger.admin;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountKind;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.account.AccountRequests;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.bootstrap.DemoReset;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.common.web.PageResponse;
import dev.coreledger.ledger.common.web.Paging;
import dev.coreledger.ledger.outbox.OutboxRepository;
import dev.coreledger.ledger.reconciliation.ReconciliationReport;
import dev.coreledger.ledger.reconciliation.ReconciliationService;
import dev.coreledger.ledger.schedule.ScheduleStatus;
import dev.coreledger.ledger.schedule.ScheduledTransferRepository;
import dev.coreledger.ledger.security.CurrentUser;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.transaction.ReviewService;
import dev.coreledger.ledger.transaction.TransactionDtos;
import dev.coreledger.ledger.transaction.TransactionDtos.TransactionDto;
import dev.coreledger.ledger.transaction.TransactionRepository;
import dev.coreledger.ledger.transaction.TransactionStatus;
import dev.coreledger.ledger.transaction.TransactionViews;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.UserDto;
import dev.coreledger.ledger.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for bank staff. The whole /api/v1/admin path needs a staff role, OPERATOR or ADMIN (see
 * SecurityConfig); actions only an admin may take check for ADMIN on top.
 */
@Tag(name = "Admin")
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final UserRepository users;
    private final AccountRepository accounts;
    private final AccountService accountService;
    private final TransactionRepository transactions;
    private final TransactionViews views;
    private final ReviewService reviewService;
    private final OutboxRepository outbox;
    private final ScheduledTransferRepository schedules;
    private final ReconciliationService reconciliation;
    private final CurrentUser currentUser;
    private final DemoReset demoReset;
    private final StaffPrivacy privacy;

    public AdminController(
            UserRepository users,
            AccountRepository accounts,
            AccountService accountService,
            TransactionRepository transactions,
            TransactionViews views,
            ReviewService reviewService,
            OutboxRepository outbox,
            ScheduledTransferRepository schedules,
            ReconciliationService reconciliation,
            CurrentUser currentUser,
            DemoReset demoReset,
            StaffPrivacy privacy) {
        this.users = users;
        this.accounts = accounts;
        this.accountService = accountService;
        this.transactions = transactions;
        this.views = views;
        this.reviewService = reviewService;
        this.outbox = outbox;
        this.schedules = schedules;
        this.reconciliation = reconciliation;
        this.currentUser = currentUser;
        this.demoReset = demoReset;
        this.privacy = privacy;
    }

    /** Headline numbers for the staff dashboard. */
    @Operation(summary = "Dashboard numbers")
    @GetMapping("/overview")
    @Transactional(readOnly = true)
    public AdminDtos.Overview overview() {
        List<MoneyDto> deposits = accounts.customerTotalsByCurrency().stream()
                .map(total -> MoneyDto.ofMinor(total.getTotalMinor(), total.getCurrency()))
                .toList();
        return new AdminDtos.Overview(
                users.countByRole(Role.CUSTOMER),
                accounts.countByKind(AccountKind.CUSTOMER),
                transactions.countByStatus(TransactionStatus.PENDING_REVIEW),
                outbox.countByPublishedAtIsNull(),
                schedules.countByStatus(ScheduleStatus.ACTIVE),
                deposits,
                privacy.view().reconciliation(reconciliation.latest().orElse(null)));
    }

    /** Searches customers by name or email. */
    @Operation(summary = "Search customers")
    @GetMapping("/customers")
    @Transactional(readOnly = true)
    public PageResponse<UserDto> customers(
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        StaffPrivacy.View view = privacy.view();
        return PageResponse.of(
                users.searchCustomers(search.trim(), view.masked(), Paging.of(page, size, Sort.by("fullName"))),
                user -> view.user(UserDto.of(user)));
    }

    /** A customer and all their accounts. */
    @Operation(summary = "Get a customer")
    @GetMapping("/customers/{id}")
    @Transactional(readOnly = true)
    public AdminDtos.CustomerDetail customer(@PathVariable UUID id) {
        StaffPrivacy.View view = privacy.view();
        UserDto customer = users.findById(id)
                .filter(user -> user.getRole() == Role.CUSTOMER)
                .map(user -> view.user(UserDto.of(user)))
                .orElseThrow(() -> ApiException.notFound("Customer"));
        return new AdminDtos.CustomerDetail(
                customer,
                accountService.listForCustomer(id).stream().map(view::account).toList());
    }

    /** Opens an account on behalf of a customer. */
    @Operation(summary = "Open an account for a customer")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/customers/{id}/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public AccountDto openAccount(@PathVariable UUID id, @Valid @RequestBody AccountRequests.Open request) {
        return accountService.open(id, request);
    }

    /** Freeze an account. */
    @Operation(summary = "Freeze an account")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/accounts/{id}/freeze")
    public AccountDto freeze(@PathVariable UUID id, @Valid @RequestBody AccountRequests.StatusChange request) {
        return accountService.freeze(id, request.reason().trim());
    }

    /** Unfreeze an account. */
    @Operation(summary = "Unfreeze an account")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/accounts/{id}/unfreeze")
    public AccountDto unfreeze(@PathVariable UUID id, @Valid @RequestBody AccountRequests.StatusChange request) {
        return accountService.unfreeze(id, request.reason().trim());
    }

    /** Close an empty account. */
    @Operation(summary = "Close an empty account")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/accounts/{id}/close")
    public AccountDto close(@PathVariable UUID id, @Valid @RequestBody AccountRequests.StatusChange request) {
        return accountService.close(id, request.reason().trim());
    }

    /** Change an account's daily limit. */
    @Operation(summary = "Change an account's daily limit")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/accounts/{id}/daily-limit")
    public AccountDto dailyLimit(@PathVariable UUID id, @Valid @RequestBody AccountRequests.DailyLimit request) {
        return accountService.changeDailyLimit(id, request.amount());
    }

    /** Transactions waiting for a decision, oldest first so nothing waits too long. */
    @Operation(summary = "Transactions waiting for review")
    @GetMapping("/reviews")
    @Transactional(readOnly = true)
    public PageResponse<TransactionDto> reviews(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return page(transactions.findByStatus(
                TransactionStatus.PENDING_REVIEW, Paging.of(page, size, Sort.by("createdAt"))));
    }

    /** Approve a held transaction. */
    @Operation(summary = "Approve a held transaction")
    @PostMapping("/reviews/{transactionId}/approve")
    public TransactionDto approve(
            @PathVariable UUID transactionId, @Valid @RequestBody TransactionDtos.ReviewRequest request) {
        LedgerTransaction approved = reviewService.approve(transactionId, request.note(), currentUser.require());
        return transactionsFor(privacy.view(), List.of(approved)).getFirst();
    }

    /** Reject a held transaction and return the money. */
    @Operation(summary = "Reject a held transaction and return the money")
    @PostMapping("/reviews/{transactionId}/reject")
    public TransactionDto reject(
            @PathVariable UUID transactionId, @Valid @RequestBody TransactionDtos.ReviewRequest request) {
        LedgerTransaction rejected = reviewService.reject(transactionId, request.note(), currentUser.require());
        return transactionsFor(privacy.view(), List.of(rejected)).getFirst();
    }

    /** All transactions in the bank, newest first, optionally by status. */
    @Operation(summary = "List all transactions")
    @GetMapping("/transactions")
    @Transactional(readOnly = true)
    public PageResponse<TransactionDto> allTransactions(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return page(transactions.search(status, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))));
    }

    /** Recent outbox events with their delivery state. */
    @Operation(summary = "Outbox monitor")
    @GetMapping("/outbox")
    @Transactional(readOnly = true)
    public PageResponse<AdminDtos.OutboxEventDto> outbox(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        StaffPrivacy.View view = privacy.view();
        return PageResponse.of(
                outbox.findAllByOrderByCreatedAtDesc(Paging.of(page, size, Sort.unsorted())),
                event -> new AdminDtos.OutboxEventDto(
                        event.getId(),
                        event.getEventType(),
                        event.getTopic(),
                        event.getAggregateType(),
                        event.getAggregateId(),
                        event.getCreatedAt(),
                        event.getPublishedAt(),
                        event.getAttempts(),
                        event.getLastError(),
                        privacy.eventPayload(view, event.getPayload())));
    }

    /** Puts the public demo back to its starting state. Only available when demo data is on. */
    @Operation(summary = "Reset the demo data")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/demo/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetDemo() {
        demoReset.run("staff");
    }

    /** Recent reconciliation runs. */
    @Operation(summary = "Recent reconciliation runs")
    @GetMapping("/reconciliation")
    public List<ReconciliationReport> reconciliationRuns() {
        StaffPrivacy.View view = privacy.view();
        return reconciliation.recent(20).stream().map(view::reconciliation).toList();
    }

    /** Run reconciliation now. */
    @Operation(summary = "Run reconciliation now")
    @PostMapping("/reconciliation")
    public ReconciliationReport runReconciliation() {
        return privacy.view()
                .reconciliation(reconciliation.run(
                        StaffPrivacy.STAFF_TRIGGER + currentUser.require().email()));
    }

    private PageResponse<TransactionDto> page(Page<LedgerTransaction> result) {
        StaffPrivacy.View view = privacy.view();
        return PageResponse.ofAll(result, rows -> transactionsFor(view, rows));
    }

    private List<TransactionDto> transactionsFor(StaffPrivacy.View view, List<LedgerTransaction> list) {
        return views.transactions(list, view::showsInFull);
    }
}
