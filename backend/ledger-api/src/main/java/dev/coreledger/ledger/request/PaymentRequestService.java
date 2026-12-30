package dev.coreledger.ledger.request;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.idempotency.IdempotencyService.IdempotentResult;
import dev.coreledger.ledger.request.PaymentRequestDtos.CreatePaymentRequest;
import dev.coreledger.ledger.request.PaymentRequestDtos.PaymentRequestDto;
import dev.coreledger.ledger.request.PaymentRequestDtos.PublicPaymentRequestDto;
import dev.coreledger.ledger.request.PaymentRequestDtos.Status;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.transaction.Commands;
import dev.coreledger.ledger.transaction.TransactionRepository;
import dev.coreledger.ledger.transaction.TransactionService;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Pay me" links. A customer asks for an amount, shares the link, and another customer pays it
 * with one click. Paying is an ordinary transfer, so limits, fraud rules and idempotency all apply.
 */
@Service
public class PaymentRequestService {

    /** Keeps one customer from flooding the system with links. */
    static final int MAX_OPEN_REQUESTS = 20;

    private static final int LIST_LIMIT = 50;

    private final PaymentRequestRepository requests;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final TransactionRepository transactions;
    private final TransactionService transactionService;
    private final AuditService audit;
    private final Clock clock;

    public PaymentRequestService(
            PaymentRequestRepository requests,
            AccountRepository accounts,
            UserRepository users,
            TransactionRepository transactions,
            TransactionService transactionService,
            AuditService audit,
            Clock clock) {
        this.requests = requests;
        this.accounts = accounts;
        this.users = users;
        this.transactions = transactions;
        this.transactionService = transactionService;
        this.audit = audit;
        this.clock = clock;
    }

    /** Creates a link asking to be paid into one of the customer's own accounts. */
    @Transactional
    public PaymentRequestDto create(AuthenticatedUser actor, CreatePaymentRequest body) {
        requireCustomer(actor);
        Account account = accounts.findById(body.accountId())
                .filter(found -> found.isOwnedBy(actor.id()))
                .orElseThrow(() -> ApiException.notFound("Account"));
        account.requireActive();
        Money amount = Money.parsePositive(body.amount(), Currency.getInstance(account.getCurrency()));
        if (requests.countByRequesterIdAndStatus(actor.id(), PaymentRequestStatus.OPEN) >= MAX_OPEN_REQUESTS) {
            throw new ApiException(
                    ErrorCode.VALIDATION_FAILED, "You can have up to 20 open requests. Cancel one to make another.");
        }
        PaymentRequest request =
                requests.save(PaymentRequest.create(actor.id(), account.getId(), amount, body.note(), clock.instant()));
        audit.record(
                AuditAction.PAYMENT_REQUEST_CREATED,
                "PAYMENT_REQUEST",
                request.getId(),
                Map.of("amount", amount.toString(), "accountNumber", account.getAccountNumber()));
        return toDtos(List.of(request)).getFirst();
    }

    /** The customer's own requests, newest first. */
    @Transactional(readOnly = true)
    public List<PaymentRequestDto> list(AuthenticatedUser actor) {
        requireCustomer(actor);
        return toDtos(requests.findByRequesterIdOrderByCreatedAtDesc(actor.id(), Limit.of(LIST_LIMIT)));
    }

    /** Stops a link from being paid. */
    @Transactional
    public PaymentRequestDto cancel(AuthenticatedUser actor, UUID id) {
        requireCustomer(actor);
        PaymentRequest request = requests.findById(id)
                .filter(found -> found.getRequesterId().equals(actor.id()))
                .orElseThrow(() -> ApiException.notFound("Payment request"));
        request.cancel(clock.instant());
        audit.record(AuditAction.PAYMENT_REQUEST_CANCELLED, "PAYMENT_REQUEST", request.getId(), Map.of());
        return toDtos(List.of(request)).getFirst();
    }

    /** What the link shows to anyone who opens it, signed in or not. */
    @Transactional(readOnly = true)
    public PublicPaymentRequestDto preview(String code) {
        PaymentRequest request = requests.findByCode(code).orElseThrow(() -> ApiException.notFound("Payment request"));
        String requester =
                users.findById(request.getRequesterId()).map(User::getFullName).orElse("");
        return new PublicPaymentRequestDto(
                request.getCode(),
                AccountService.shortenName(requester),
                MoneyDto.of(request.amount()),
                request.getNote(),
                statusOf(request, clock.instant()),
                request.getExpiresAt());
    }

    /**
     * Pays a request from one of the payer's accounts. The request row is locked first, so if two
     * people pay the same link at the same moment, only one payment goes through.
     */
    @Transactional
    public IdempotentResult pay(AuthenticatedUser actor, String code, UUID sourceAccountId, String idempotencyKey) {
        requireCustomer(actor);
        PaymentRequest request = requests.lockByCode(code).orElseThrow(() -> ApiException.notFound("Payment request"));
        if (request.getRequesterId().equals(actor.id())) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "You can't pay your own request");
        }
        if (request.getStatus() == PaymentRequestStatus.PAID && actor.id().equals(request.getPaidBy())) {
            // The payer is retrying after the payment already went through: answer with that payment.
            return new IdempotentResult(
                    transactions.findById(request.getTransactionId()).orElseThrow(), true);
        }
        Instant now = clock.instant();
        request.requirePayable(now);
        Account destination = accounts.findById(request.getAccountId()).orElseThrow();
        IdempotentResult result = transactionService.transfer(
                actor,
                new Commands.Transfer(
                        sourceAccountId,
                        destination.getAccountNumber(),
                        request.amount().toPlainString(),
                        request.getNote() == null ? "Payment request" : request.getNote(),
                        idempotencyKey));
        request.markPaid(actor.id(), result.transaction().getId(), now);
        audit.record(
                AuditAction.PAYMENT_REQUEST_PAID,
                "PAYMENT_REQUEST",
                request.getId(),
                Map.of("transactionId", result.transaction().getId().toString()));
        return result;
    }

    private List<PaymentRequestDto> toDtos(List<PaymentRequest> list) {
        Set<UUID> accountIds = list.stream().map(PaymentRequest::getAccountId).collect(Collectors.toSet());
        Map<UUID, Account> accountsById = accounts.findAllById(accountIds).stream()
                .collect(Collectors.toMap(Account::getId, Function.identity()));
        Set<UUID> payerIds = new HashSet<>();
        list.stream().map(PaymentRequest::getPaidBy).filter(id -> id != null).forEach(payerIds::add);
        Map<UUID, String> payerNames = users.findAllById(payerIds).stream()
                .collect(Collectors.toMap(User::getId, user -> AccountService.shortenName(user.getFullName())));
        Instant now = clock.instant();
        return list.stream()
                .map(request -> {
                    Account account = accountsById.get(request.getAccountId());
                    return new PaymentRequestDto(
                            request.getId(),
                            request.getCode(),
                            account.getId(),
                            account.getName(),
                            account.getAccountNumber(),
                            MoneyDto.of(request.amount()),
                            request.getNote(),
                            statusOf(request, now),
                            request.getPaidBy() == null ? null : payerNames.get(request.getPaidBy()),
                            request.getTransactionId(),
                            request.getCreatedAt(),
                            request.getExpiresAt(),
                            request.getClosedAt());
                })
                .toList();
    }

    private static Status statusOf(PaymentRequest request, Instant now) {
        if (request.isExpired(now)) {
            return Status.EXPIRED;
        }
        return Status.valueOf(request.getStatus().name());
    }

    private static void requireCustomer(AuthenticatedUser actor) {
        if (actor.isStaff()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Payment requests are for customers");
        }
    }
}
