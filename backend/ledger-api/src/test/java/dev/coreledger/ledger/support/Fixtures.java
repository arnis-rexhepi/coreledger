package dev.coreledger.ledger.support;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountRequests;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.transaction.Commands;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.transaction.TransactionService;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

/** Helpers that create customers, accounts and money through the real services. */
@TestComponent
public class Fixtures {

    public static final String PASSWORD = "correct-horse-battery";

    private final UserRepository users;
    private final AccountService accountService;
    private final TransactionService transactionService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public Fixtures(
            UserRepository users,
            AccountService accountService,
            TransactionService transactionService,
            PasswordEncoder passwordEncoder,
            TransactionTemplate transactionTemplate,
            Clock clock) {
        this.users = users;
        this.accountService = accountService;
        this.transactionService = transactionService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    /** A new customer with a unique email. */
    public AuthenticatedUser customer(String name) {
        return user(name, Role.CUSTOMER);
    }

    public AuthenticatedUser admin() {
        return user("Staff Member", Role.ADMIN);
    }

    public AuthenticatedUser user(String name, Role role) {
        String email = name.toLowerCase().replace(' ', '.') + "+" + UUID.randomUUID() + "@example.com";
        User user = transactionTemplate.execute(
                _ -> users.save(new User(email, passwordEncoder.encode(PASSWORD), name, role, clock.instant())));
        return new AuthenticatedUser(user.getId(), user.getEmail(), role);
    }

    public AccountDto account(AuthenticatedUser customer, String currency) {
        return accountService.open(customer.id(), new AccountRequests.Open("Test " + currency, currency));
    }

    /** Opens an account and deposits an opening balance. */
    public AccountDto fundedAccount(AuthenticatedUser customer, String currency, String amount) {
        AccountDto account = account(customer, currency);
        deposit(customer, account, amount);
        return account;
    }

    public LedgerTransaction deposit(AuthenticatedUser customer, AccountDto account, String amount) {
        return transactionService
                .deposit(customer, new Commands.Deposit(account.id(), amount, "Test deposit", key()))
                .transaction();
    }

    public LedgerTransaction transfer(AuthenticatedUser customer, AccountDto from, AccountDto to, String amount) {
        return transactionService
                .transfer(
                        customer, new Commands.Transfer(from.id(), to.accountNumber(), amount, "Test transfer", key()))
                .transaction();
    }

    public static String key() {
        return "test-" + UUID.randomUUID();
    }
}
