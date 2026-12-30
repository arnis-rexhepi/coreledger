package dev.coreledger.ledger.bootstrap;

import dev.coreledger.ledger.account.AccountDto;
import dev.coreledger.ledger.account.AccountRequests;
import dev.coreledger.ledger.account.AccountService;
import dev.coreledger.ledger.auth.twofactor.SecretCipher;
import dev.coreledger.ledger.common.error.ApiException;
import dev.coreledger.ledger.common.money.Money;
import dev.coreledger.ledger.config.BankClock;
import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.reconciliation.ReconciliationService;
import dev.coreledger.ledger.schedule.Frequency;
import dev.coreledger.ledger.schedule.ScheduledTransferRequest;
import dev.coreledger.ledger.schedule.ScheduledTransferService;
import dev.coreledger.ledger.security.AuthenticatedUser;
import dev.coreledger.ledger.transaction.Commands;
import dev.coreledger.ledger.transaction.LedgerTransaction;
import dev.coreledger.ledger.transaction.ReviewService;
import dev.coreledger.ledger.transaction.TransactionService;
import dev.coreledger.ledger.transaction.TransactionStatus;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fills an empty database with five demo customers and about three months of believable
 * history. Everything goes through the real services (with the clock moved into the past),
 * so the demo data obeys exactly the same rules as real data and the books still balance.
 */
@Component
@Order(2)
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final int HISTORY_DAYS = 90;

    private final CoreLedgerProperties properties;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AccountService accountService;
    private final TransactionService transactionService;
    private final ReviewService reviewService;
    private final ScheduledTransferService scheduledTransferService;
    private final ReconciliationService reconciliationService;
    private final TransactionTemplate transactionTemplate;
    private final BankClock clock;

    private final Map<String, Customer> customers = new LinkedHashMap<>();
    private final List<Step> steps = new ArrayList<>();
    private static final long RANDOM_SEED = 20_26L;

    private final SecretCipher cipher;
    private Random random = new Random(RANDOM_SEED);
    private int keyCounter;

    public DemoDataSeeder(
            CoreLedgerProperties properties,
            UserRepository users,
            PasswordEncoder passwordEncoder,
            AccountService accountService,
            TransactionService transactionService,
            ReviewService reviewService,
            ScheduledTransferService scheduledTransferService,
            ReconciliationService reconciliationService,
            TransactionTemplate transactionTemplate,
            BankClock clock,
            SecretCipher cipher) {
        this.cipher = cipher;
        this.properties = properties;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.accountService = accountService;
        this.transactionService = transactionService;
        this.reviewService = reviewService;
        this.scheduledTransferService = scheduledTransferService;
        this.reconciliationService = reconciliationService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!isEnabled()) {
            return;
        }
        ensureDemoStaff();
        if (users.countByRole(Role.CUSTOMER) == 0) {
            seed();
        }
        markDemoUsers();
    }

    /** The demo customers' email addresses. */
    public static final List<String> DEMO_CUSTOMER_EMAILS = List.of(
            "ana.lopez@example.com",
            "ben.carter@example.com",
            "chloe.martin@example.com",
            "david.okafor@example.com",
            "emma.schmidt@example.com");

    /** Flags the demo people as shared demo users, also in databases seeded before the flag existed. */
    private void markDemoUsers() {
        List<String> emails = new ArrayList<>(DEMO_CUSTOMER_EMAILS);
        emails.add(properties.bootstrap().demoStaffEmail().trim().toLowerCase());
        Integer changed = transactionTemplate.execute(_ -> users.markDemo(emails));
        if (changed != null && changed > 0) {
            log.info("Marked {} demo users", changed);
        }
    }

    /** True when demo data is switched on and has a usable password. */
    public boolean isEnabled() {
        CoreLedgerProperties.Bootstrap bootstrap = properties.bootstrap();
        if (!bootstrap.demoData()) {
            return false;
        }
        if (bootstrap.demoPassword().length() < 10) {
            log.warn(
                    "Demo data is on but coreledger.bootstrap.demo-password is missing or shorter than 10 characters; skipping");
            return false;
        }
        return true;
    }

    /**
     * Creates the demo operator if it is missing. Like all staff it signs in with a two-factor code;
     * its secret is shared with the web app so the demo button can sign in without a phone.
     */
    public void ensureDemoStaff() {
        CoreLedgerProperties.Bootstrap bootstrap = properties.bootstrap();
        if (bootstrap.demoStaffTotpSecret().isBlank() || users.existsByEmail(bootstrap.demoStaffEmail())) {
            return;
        }
        transactionTemplate.executeWithoutResult(_ -> {
            User staff = new User(
                    bootstrap.demoStaffEmail(),
                    passwordEncoder.encode(bootstrap.demoPassword()),
                    "Riley Morgan",
                    Role.OPERATOR,
                    clock.instant());
            staff.enableTwoFactor(cipher.encrypt(bootstrap.demoStaffTotpSecret().trim()), null, clock.instant());
            staff.markAsDemo();
            users.save(staff);
        });
        log.info("Created demo operator {}", bootstrap.demoStaffEmail());
    }

    /** Creates the demo customers and about three months of history. Expects no customers to exist. */
    public void seed() {
        customers.clear();
        steps.clear();
        random = new Random(RANDOM_SEED);
        keyCounter = 0;
        log.info("Seeding demo data...");
        ZoneId zone = properties.bankZone();
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate start = today.minusDays(HISTORY_DAYS);
        Instant opened = start.atTime(9, 12).atZone(zone).toInstant();

        clock.runAt(opened, () -> {
            createCustomers();
            return null;
        });
        planHistory(start, today, zone);
        steps.sort(Comparator.comparing(Step::at));
        int done = 0;
        for (Step step : steps) {
            try {
                clock.runAt(step.at(), step.action());
                done++;
            } catch (ApiException e) {
                // Rules like "not enough money" can refuse a random step; that's realistic, so skip it.
                log.debug("Demo step skipped: {}", e.getMessage());
            }
        }
        createSchedules(today);
        reconciliationService.run("demo seeder");
        log.info("Demo data ready: {} customers, {} operations", customers.size(), done);
    }

    private void createCustomers() {
        customer("ana", "Ana Lopez", DEMO_CUSTOMER_EMAILS.get(0), "Main account", "EUR", "Travel", "USD");
        customer("ben", "Ben Carter", DEMO_CUSTOMER_EMAILS.get(1), "Main account", "EUR", "UK account", "GBP");
        customer("chloe", "Chloe Martin", DEMO_CUSTOMER_EMAILS.get(2), "Main account", "EUR", "Savings", "EUR");
        customer("david", "David Okafor", DEMO_CUSTOMER_EMAILS.get(3), "Main account", "EUR", "Swiss account", "CHF");
        customer("emma", "Emma Schmidt", DEMO_CUSTOMER_EMAILS.get(4), "Main account", "EUR", null, null);
    }

    private void customer(
            String key,
            String name,
            String email,
            String mainName,
            String mainCurrency,
            String secondName,
            String secondCurrency) {
        transactionTemplate.executeWithoutResult(_ -> {
            User demoUser = new User(
                    email,
                    passwordEncoder.encode(properties.bootstrap().demoPassword()),
                    name,
                    Role.CUSTOMER,
                    clock.instant());
            demoUser.markAsDemo();
            User user = users.save(demoUser);
            AccountDto main = accountService.openForNewCustomer(user, new AccountRequests.Open(mainName, mainCurrency));
            AccountDto second = secondName == null
                    ? null
                    : accountService.openForNewCustomer(user, new AccountRequests.Open(secondName, secondCurrency));
            customers.put(key, new Customer(new AuthenticatedUser(user.getId(), email, Role.CUSTOMER), main, second));
        });
    }

    private void planHistory(LocalDate start, LocalDate today, ZoneId zone) {
        Customer ana = customers.get("ana");
        Customer ben = customers.get("ben");
        Customer chloe = customers.get("chloe");
        Customer david = customers.get("david");
        Customer emma = customers.get("emma");

        at(start, 9, 30, zone, () -> deposit(david, david.main(), "24000.00", "Opening deposit"));
        at(start, 10, 5, zone, () -> deposit(ben, ben.second(), "1800.00", "Opening deposit"));
        at(start, 11, 40, zone, () -> deposit(chloe, chloe.second(), "2500.00", "Opening deposit"));

        String[] small = {
            "Dinner split", "Concert tickets", "Taxi home", "Groceries", "Birthday gift", "Book club",
            "Coffee beans", "Football tickets", "Cinema", "Weekend trip fuel", "Pizza night", "Paddle court"
        };
        List<Customer> friends = List.of(ana, ben, chloe, david, emma);

        for (LocalDate day = start; !day.isAfter(today); day = day.plusDays(1)) {
            LocalDate current = day;
            if (day.getDayOfMonth() == 1 || day.equals(start)) {
                at(day, 8, 2, zone, () -> deposit(ana, ana.main(), "3450.00", "Salary - Northwind Design"));
                at(day, 8, 4, zone, () -> deposit(ben, ben.main(), "4120.00", "Salary - Harbor Logistics"));
                at(day, 8, 6, zone, () -> deposit(chloe, chloe.main(), "2780.00", "Salary - City Library"));
                at(day, 8, 9, zone, () -> deposit(david, david.main(), "5200.00", "Salary - Alpine Health"));
                at(day, 8, 11, zone, () -> deposit(emma, emma.main(), "2950.00", "Salary - Riverside School"));
            }
            if (day.getDayOfMonth() == 3) {
                at(day, 9, 15, zone, () -> transfer(ana, ana.main(), ben.main(), "1150.00", "Rent - Apartment 4B"));
                at(day, 9, 48, zone, () -> transfer(emma, emma.main(), ben.main(), "980.00", "Rent - Studio 2"));
            }
            if (day.getDayOfWeek() == DayOfWeek.MONDAY) {
                at(day, 7, 30, zone, () -> transfer(chloe, chloe.main(), chloe.second(), "150.00", "Weekly savings"));
            }
            if (day.getDayOfWeek() == DayOfWeek.SATURDAY) {
                for (Customer customer : friends) {
                    at(
                            day,
                            10 + random.nextInt(8),
                            random.nextInt(60),
                            zone,
                            () -> withdraw(customer, customer.main(), amount(40, 160), "ATM withdrawal"));
                }
            }
            int count = random.nextInt(3);
            for (int i = 0; i < count; i++) {
                Customer from = friends.get(random.nextInt(friends.size()));
                Customer to = friends.get(random.nextInt(friends.size()));
                if (from == to) {
                    continue;
                }
                String description = small[random.nextInt(small.length)];
                String value = amount(8, 120);
                at(
                        current,
                        12 + random.nextInt(9),
                        random.nextInt(60),
                        zone,
                        () -> transfer(from, from.main(), to.main(), value, description));
            }
        }

        LocalDate exchangeDay = today.minusDays(40);
        at(exchangeDay, 14, 20, zone, () -> exchange(ana, ana.main(), ana.second(), "600.00"));
        at(today.minusDays(18), 16, 5, zone, () -> exchange(david, david.main(), david.second(), "900.00"));
        at(today.minusDays(25), 11, 10, zone, () -> exchange(ben, ben.main(), ben.second(), "350.00"));

        // A large transfer the fraud rules hold, and that staff rejected.
        at(today.minusDays(9), 15, 32, zone, () -> {
            LedgerTransaction held = transfer(david, david.main(), emma.main(), "6200.00", "Invoice 2291");
            adminReview(held, false, "Recipient could not confirm the invoice. Funds returned to sender.");
            return held;
        });
        // And one that is still waiting for a decision, so the review queue isn't empty.
        at(
                today.minusDays(1),
                17,
                44,
                zone,
                () -> transfer(david, david.main(), ana.main(), "7500.00", "Car purchase - used hatchback"));
    }

    private void createSchedules(LocalDate today) {
        Customer ana = customers.get("ana");
        Customer ben = customers.get("ben");
        Customer chloe = customers.get("chloe");
        LocalDate nextThird = today.getDayOfMonth() < 3
                ? today.withDayOfMonth(3)
                : today.plusMonths(1).withDayOfMonth(3);
        LocalDate nextMonday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        scheduledTransferService.create(
                ana.user(),
                new ScheduledTransferRequest(
                        ana.main().id(),
                        ben.main().accountNumber(),
                        "1150.00",
                        "Rent - Apartment 4B",
                        Frequency.MONTHLY,
                        nextThird,
                        null));
        scheduledTransferService.create(
                chloe.user(),
                new ScheduledTransferRequest(
                        chloe.main().id(),
                        chloe.second().accountNumber(),
                        "150.00",
                        "Weekly savings",
                        Frequency.WEEKLY,
                        nextMonday,
                        null));
    }

    private void adminReview(LedgerTransaction transaction, boolean approve, String note) {
        if (transaction.getStatus() != TransactionStatus.PENDING_REVIEW) {
            return;
        }
        User staff = users.findByEmail(properties.bootstrap().demoStaffEmail())
                .or(() -> users.findByEmail(properties.bootstrap().adminEmail()))
                .orElse(null);
        if (staff == null) {
            return;
        }
        AuthenticatedUser reviewer = new AuthenticatedUser(staff.getId(), staff.getEmail(), staff.getRole());
        clock.runAt(
                clock.instant().plusSeconds(3 * 3600),
                () -> approve
                        ? reviewService.approve(transaction.getId(), note, reviewer)
                        : reviewService.reject(transaction.getId(), note, reviewer));
    }

    private LedgerTransaction deposit(Customer customer, AccountDto account, String amount, String description) {
        return transactionService
                .deposit(customer.user(), new Commands.Deposit(account.id(), amount, description, nextKey()))
                .transaction();
    }

    private LedgerTransaction withdraw(Customer customer, AccountDto account, String amount, String description) {
        return transactionService
                .withdraw(customer.user(), new Commands.Withdrawal(account.id(), amount, description, nextKey()))
                .transaction();
    }

    private LedgerTransaction transfer(
            Customer customer, AccountDto from, AccountDto to, String amount, String description) {
        return transactionService
                .transfer(
                        customer.user(),
                        new Commands.Transfer(from.id(), to.accountNumber(), amount, description, nextKey()))
                .transaction();
    }

    private LedgerTransaction exchange(Customer customer, AccountDto from, AccountDto to, String amount) {
        return transactionService
                .exchange(customer.user(), new Commands.Exchange(from.id(), to.id(), amount, nextKey()))
                .transaction();
    }

    private void at(LocalDate day, int hour, int minute, ZoneId zone, Supplier<LedgerTransaction> action) {
        Instant moment = day.atTime(LocalTime.of(hour, minute, random.nextInt(60)))
                .atZone(zone)
                .toInstant();
        if (moment.isBefore(clock.instant())) {
            steps.add(new Step(moment, action));
        }
    }

    /** A random amount between min and max (whole euros), with cents, as a decimal string. */
    private String amount(int min, int max) {
        long cents = min * 100L + random.nextInt((max - min) * 100);
        return Money.ofMinor(cents, "EUR").toPlainString();
    }

    private String nextKey() {
        return "demo-seed-" + (++keyCounter);
    }

    private record Customer(AuthenticatedUser user, AccountDto main, AccountDto second) {}

    private record Step(Instant at, Supplier<LedgerTransaction> action) {}
}
