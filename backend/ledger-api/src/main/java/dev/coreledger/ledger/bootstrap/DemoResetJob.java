package dev.coreledger.ledger.bootstrap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Resets the public demo on a schedule (by default every night), when switched on. A free server
 * sleeps when nobody visits, so a reset that fell into that time is run as soon as it wakes.
 */
@Component
@ConditionalOnProperty(name = "coreledger.demo.reset-enabled", havingValue = "true")
class DemoResetJob {

    private final DemoReset reset;
    private final boolean schedulingEnabled;

    DemoResetJob(DemoReset reset, @Value("${coreledger.scheduling.enabled:true}") boolean schedulingEnabled) {
        this.reset = reset;
        this.schedulingEnabled = schedulingEnabled;
    }

    // Runs before the API reports itself ready, so the first visitor already gets the fresh demo.
    @EventListener(ApplicationReadyEvent.class)
    void catchUpAfterStartup() {
        if (schedulingEnabled) {
            reset.catchUpIfMissed();
        }
    }

    @Scheduled(cron = "${coreledger.demo.reset-cron:0 0 3 * * *}", zone = "${coreledger.bank-zone:UTC}")
    void resetNightly() {
        reset.run("schedule");
    }
}
