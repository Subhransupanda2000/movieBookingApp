package com.screenhouse.shared.eventing;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import java.util.List;

@Configuration
public class KafkaTopicsConfiguration {
    @Bean
    KafkaAdmin.NewTopics platformTopics() {
        int partitions = Integer.parseInt(System.getenv().getOrDefault("KAFKA_TOPIC_PARTITIONS", "6"));
        short replicas = Short.parseShort(System.getenv().getOrDefault("KAFKA_TOPIC_REPLICATION_FACTOR", "1"));
        List<NewTopic> topics = List.of("booking-created", "seat-reserved", "payment-initiated", "payment-successful", "payment-failed",
                "booking-confirmed", "booking-cancelled", "seat-released", "notification-requested", "movie-catalogue-updated", "user-registered",
                "review-submitted", "review-published", "review-moderated", "recommendation-signal-recorded")
                .stream().flatMap(name -> java.util.stream.Stream.of(
                        TopicBuilder.name(name).partitions(partitions).replicas(replicas).build(),
                        TopicBuilder.name(name + ".DLT").partitions(partitions).replicas(replicas).build()))
                .toList();
        return new KafkaAdmin.NewTopics(topics.toArray(NewTopic[]::new));
    }
}
