package dev.coreledger.ledger.bootstrap;

import dev.coreledger.ledger.config.CoreLedgerProperties;
import dev.coreledger.ledger.user.Role;
import dev.coreledger.ledger.user.User;
import dev.coreledger.ledger.user.UserRepository;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first staff user from configuration. Staff can't sign up through the API,
 * so without this nobody could ever reach the admin screens.
 */
@Component
@Order(1)
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final CoreLedgerProperties properties;
    private final Clock clock;

    public AdminBootstrap(
            UserRepository users, PasswordEncoder passwordEncoder, CoreLedgerProperties properties, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        CoreLedgerProperties.Bootstrap bootstrap = properties.bootstrap();
        if (bootstrap.adminEmail().isBlank() || bootstrap.adminPassword().isBlank()) {
            return;
        }
        if (users.existsByEmail(bootstrap.adminEmail())) {
            return;
        }
        if (bootstrap.adminPassword().length() < 12) {
            throw new IllegalStateException("The bootstrap admin password must be at least 12 characters");
        }
        users.save(new User(
                bootstrap.adminEmail(),
                passwordEncoder.encode(bootstrap.adminPassword()),
                bootstrap.adminName(),
                Role.ADMIN,
                clock.instant()));
        log.info("Created staff user {}", bootstrap.adminEmail());
    }
}
