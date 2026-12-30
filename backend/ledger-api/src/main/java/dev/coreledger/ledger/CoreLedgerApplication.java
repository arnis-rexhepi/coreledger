package dev.coreledger.ledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point of the CoreLedger banking API. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class CoreLedgerApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreLedgerApplication.class, args);
    }
}
