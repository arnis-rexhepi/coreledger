package dev.coreledger.ledger.config;

import dev.coreledger.events.Topics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/** Creates the Kafka topics on startup if they don't exist yet. Only used when events go to Kafka. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "coreledger.events.transport", havingValue = "KAFKA", matchIfMissing = true)
public class KafkaTopicsConfig {

    // Three partitions let up to three consumer instances share the work; one replica is enough locally.
    @Bean
    NewTopic accountsTopic() {
        return TopicBuilder.name(Topics.ACCOUNTS).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic transactionsTopic() {
        return TopicBuilder.name(Topics.TRANSACTIONS).partitions(3).replicas(1).build();
    }
}
