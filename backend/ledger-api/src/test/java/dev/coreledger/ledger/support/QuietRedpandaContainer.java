package dev.coreledger.ledger.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.redpanda.RedpandaContainer;

/**
 * A Redpanda broker for tests, with its usage reporting to Redpanda Data turned off. Testcontainers
 * writes its own bootstrap file, so the setting is changed through rpk as soon as the broker is up.
 */
public class QuietRedpandaContainer extends RedpandaContainer {

    public QuietRedpandaContainer() {
        super("redpandadata/redpanda:v26.1.22");
    }

    @Override
    public void start() {
        super.start();
        try {
            ExecResult result = execInContainer("rpk", "cluster", "config", "set", "enable_metrics_reporter", "false");
            if (result.getExitCode() != 0) {
                throw new IllegalStateException("Could not turn off Redpanda usage reporting: " + result.getStderr());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
