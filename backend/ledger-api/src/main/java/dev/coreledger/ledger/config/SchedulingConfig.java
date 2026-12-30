package dev.coreledger.ledger.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on background jobs (outbox relay, scheduled transfers, reconciliation). Tests switch it off to run jobs by hand. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "coreledger.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {}
