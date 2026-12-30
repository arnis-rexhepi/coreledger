package dev.coreledger.ledger.topup;

import dev.coreledger.ledger.account.Account;
import dev.coreledger.ledger.account.AccountRepository;
import dev.coreledger.ledger.audit.AuditAction;
import dev.coreledger.ledger.audit.AuditService;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.error.ErrorCode;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.common.money.MoneyDto;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.topup.CardPayments.Checkout;
import dev.coreledger.ledger.topup.CardPayments.CheckoutRequest;
import dev.coreledger.ledger.topup.TopUpDtos.TopUpDto;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.transaction.TransactionService;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Card top-ups: the customer pays on Stripe's page, and the money is added only after the API has
 * asked Stripe itself that the payment went through. Calls to Stripe happen outside database
 * transactions, so a slow answer never holds a lock on an account.
 */
@Service
public class CardTopUpService {

    private static final Logger log = LoggerFactory.getLogger(CardTopUpService.class);

    private final CardTopUpRepository topUps;
    private final AccountRepository accounts;
    private final UserRepository users;
    private final TransactionService transactionService;
    private final CardPayments payments;
    private final AuditService audit;
    private final CoreLedgerProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public CardTopUpService(
            CardTopUpRepository topUps,
            AccountRepository accounts,
            UserRepository users,
            TransactionService transactionService,
            CardPayments payments,
            AuditService audit,
            CoreLedgerProperties properties,
            TransactionTemplate transactionTemplate,
            Clock clock) {
        this.topUps = topUps;
        this.accounts = accounts;
        this.users = users;
        this.transactionService = transactionService;
        this.payments = payments;
        this.audit = audit;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /** Whether card top-ups are on and what amounts they allow. */
    public TopUpDtos.TopUpOptions options() {
        var settings = properties.cardTopUps();
        return new TopUpDtos.TopUpOptions(
                payments.enabled(),
                true,
                settings.minAmount().setScale(2, RoundingMode.UNNECESSARY).toPlainString(),
                settings.maxAmount().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
    }

    /** Records a pending top-up and opens a Stripe payment page for it. */
    public TopUpDtos.TopUpStarted start(AuthenticatedUser customer, TopUpDtos.TopUpStartRequest request) {
        if (!payments.enabled()) {
            throw new ApiException(ErrorCode.CARD_PAYMENTS_UNAVAILABLE, "Card top-ups are not switched on");
        }
        if (customer.isStaff()) {
            throw new ApiException(ErrorCode.FORBIDDEN, "Only customers can top up their accounts");
        }
        Account account = accounts.findById(request.accountId())
                .filter(found -> found.isOwnedBy(customer.id()))
                .orElseThrow(() -> ApiException.notFound("Account"));
        account.requireActive();
        Money amount = withinLimits(request.amount(), Currency.getInstance(account.getCurrency()));

        CardTopUp topUp = transactionTemplate.execute(_ -> {
            CardTopUp created = topUps.save(CardTopUp.start(customer.id(), account.getId(), amount, clock.instant()));
            audit.record(
                    AuditAction.CARD_TOP_UP_STARTED,
                    "ACCOUNT",
                    account.getId(),
                    Map.of("topUpId", created.getId().toString(), "amount", amount.toPlainString()));
            return created;
        });

        String web = properties.publicWebUrl().replaceAll("/+$", "");
        Checkout checkout = payments.startCheckout(new CheckoutRequest(
                topUp.getId(),
                amount.minorUnits(),
                amount.currencyCode(),
                // Stripe fills in {CHECKOUT_SESSION_ID} itself when it sends the customer back.
                web + "/top-ups/return?session_id={CHECKOUT_SESSION_ID}",
                web + "/accounts/" + account.getId() + "?top-up=cancelled"));

        transactionTemplate.executeWithoutResult(
                _ -> topUps.findById(topUp.getId()).orElseThrow().attachCheckout(checkout.id()));
        return new TopUpDtos.TopUpStarted(topUp.getId(), checkout.url());
    }

    /** Called when the customer comes back from Stripe's page. Adds the money if Stripe confirms. */
    public TopUpDto confirm(AuthenticatedUser customer, String sessionId) {
        CardTopUp topUp = topUps.findByStripeSessionId(sessionId)
                .filter(found -> found.getCustomerId().equals(customer.id()))
                .orElseThrow(() -> ApiException.notFound("Top-up"));
        return settle(topUp.getId(), sessionId);
    }

    /** Called by Stripe itself when a payment page finishes, in case the customer never came back. */
    public void handleCallback(String payload, String signature) {
        Optional<String> sessionId = payments.completedCheckoutFromCallback(payload, signature);
        if (sessionId.isEmpty()) {
            return;
        }
        Optional<CardTopUp> topUp = topUps.findByStripeSessionId(sessionId.get());
        if (topUp.isEmpty()) {
            // Payments made outside CoreLedger (or before a demo reset) have nothing to settle.
            log.info("Stripe reported a payment page this bank doesn't know; ignored");
            return;
        }
        settle(topUp.get().getId(), sessionId.get());
    }

    // Asks Stripe how the payment ended, then adds the money at most once.
    private TopUpDto settle(UUID topUpId, String sessionId) {
        // A finished top-up can't change any more, so reloading the result page needn't ask Stripe again.
        CardTopUp current = topUps.findById(topUpId).orElseThrow(() -> ApiException.notFound("Top-up"));
        if (!current.isPending()) {
            return toDto(current);
        }
        Checkout checkout = payments.findCheckout(sessionId);
        return transactionTemplate.execute(_ -> {
            CardTopUp topUp = topUps.lockById(topUpId).orElseThrow(() -> ApiException.notFound("Top-up"));
            if (topUp.isPending() && checkout.paid()) {
                if (matches(topUp, checkout)) {
                    User customer = users.findById(topUp.getCustomerId()).orElseThrow();
                    LedgerTransaction credit =
                            transactionService.cardTopUp(customer, topUp.getAccountId(), topUp.amount(), topUp.getId());
                    topUp.complete(credit.getId(), clock.instant());
                } else {
                    log.warn("Stripe reported a different amount or reference for top-up {}; not credited", topUpId);
                    topUp.fail("Stripe reported a different payment than was started", clock.instant());
                }
            }
            return toDto(topUp);
        });
    }

    // The page must be the one made for this top-up, for exactly the amount and currency started.
    private static boolean matches(CardTopUp topUp, Checkout checkout) {
        return topUp.getId().toString().equals(checkout.reference())
                && topUp.getAmountMinor() == checkout.amountMinor()
                && topUp.getCurrency().equals(checkout.currency());
    }

    private Money withinLimits(String input, Currency currency) {
        Money amount = Money.parsePositive(input, currency);
        var settings = properties.cardTopUps();
        Money min = Money.fromDecimal(settings.minAmount(), currency, RoundingMode.HALF_EVEN);
        Money max = Money.fromDecimal(settings.maxAmount(), currency, RoundingMode.HALF_EVEN);
        if (amount.minorUnits() < min.minorUnits() || amount.minorUnits() > max.minorUnits()) {
            throw new ApiException(
                    ErrorCode.INVALID_AMOUNT,
                    "A card top-up can be between " + min.toPlainString() + " and " + max.toPlainString() + " "
                            + currency.getCurrencyCode());
        }
        return amount;
    }

    private TopUpDto toDto(CardTopUp topUp) {
        String accountName =
                accounts.findById(topUp.getAccountId()).map(Account::getName).orElse("");
        return new TopUpDto(
                topUp.getId(),
                topUp.getStatus(),
                MoneyDto.of(topUp.amount()),
                topUp.getAccountId(),
                accountName,
                topUp.getTransactionId(),
                topUp.getCreatedAt(),
                topUp.getCompletedAt());
    }
}
