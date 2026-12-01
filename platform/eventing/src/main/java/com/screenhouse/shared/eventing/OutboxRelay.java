package com.screenhouse.shared.eventing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int BATCH_SIZE = 100;
    private static final int MAX_ATTEMPTS = 20;
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transactions;

    public OutboxRelay(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transactions = transactions;
    }

    @Scheduled(fixedDelayString = "${eventing.outbox.poll-delay:250}")
    public void publishBatch() {
        List<OutboxRow> rows = transactions.execute(status -> {
            List<OutboxRow> due = jdbc.query("""
                    SELECT event_id,topic,event_key,payload,attempts
                    FROM outbox_event
                    WHERE (status='PENDING' AND next_attempt_at <= now())
                       OR (status='PROCESSING' AND lease_until < now())
                    ORDER BY created_at
                    LIMIT ? FOR UPDATE SKIP LOCKED
                    """, (rs, rowNum) -> new OutboxRow(UUID.fromString(rs.getString("event_id")),
                    rs.getString("topic"), rs.getString("event_key"), rs.getString("payload"), rs.getInt("attempts")), BATCH_SIZE);
            for (OutboxRow row : due) jdbc.update("UPDATE outbox_event SET status='PROCESSING',attempts=attempts+1,lease_until=now()+interval '30 seconds' WHERE event_id=?", row.id());
            return due;
        });
        if (rows == null) return;
        for (OutboxRow row : rows) publish(row);
    }

    private void publish(OutboxRow row) {
        try {
            kafka.send(row.topic(), row.key(), row.payload()).get(5, TimeUnit.SECONDS);
            transactions.executeWithoutResult(status -> jdbc.update("UPDATE outbox_event SET status='DISPATCHED',published_at=now(),lease_until=NULL,last_error=NULL WHERE event_id=? AND status='PROCESSING'", row.id()));
        } catch (Exception ex) {
            int nextAttempt = row.attempts() + 1;
            boolean dead = nextAttempt >= MAX_ATTEMPTS;
            long delaySeconds = Math.min(300, 1L << Math.min(nextAttempt, 8));
            String message = abbreviate(ex.toString());
            transactions.executeWithoutResult(status -> jdbc.update("UPDATE outbox_event SET status=?,lease_until=NULL,last_error=?,next_attempt_at=now()+(? * interval '1 second') WHERE event_id=? AND status='PROCESSING'",
                    dead ? "DEAD" : "PENDING", message, delaySeconds, row.id()));
            log.warn("Outbox event {} delivery failed (attempt {}, dead={})", row.id(), nextAttempt, dead, ex);
        }
    }

    private static String abbreviate(String value) { return value.length() <= 1000 ? value : value.substring(0, 1000); }
    private record OutboxRow(UUID id, String topic, String key, String payload, int attempts) { }
}
