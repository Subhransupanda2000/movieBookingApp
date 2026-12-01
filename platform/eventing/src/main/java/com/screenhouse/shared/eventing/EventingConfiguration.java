package com.screenhouse.shared.eventing;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@Import(KafkaTopicsConfiguration.class)
public class EventingConfiguration {
    @Bean
    OutboxStore outboxStore(JdbcTemplate jdbc, ObjectMapper mapper) { return new OutboxStore(jdbc, mapper); }

    @Bean
    OutboxRelay outboxRelay(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate transactions) {
        return new OutboxRelay(jdbc, kafka, transactions);
    }
}
