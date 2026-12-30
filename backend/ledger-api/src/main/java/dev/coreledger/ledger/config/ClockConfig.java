package dev.coreledger.ledger.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Code asks this clock for "now" instead of calling Instant.now(), so tests and the demo seeder can control time. */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    BankClock clock() {
        return new BankClock(Clock.systemUTC());
    }
}
