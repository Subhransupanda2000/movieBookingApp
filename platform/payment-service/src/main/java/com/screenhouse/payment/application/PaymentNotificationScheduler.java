package com.screenhouse.payment.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentNotificationScheduler {
    private static final Logger log = LoggerFactory.getLogger(PaymentNotificationScheduler.class);
    private final PaymentStore store;
    private final PaymentOrchestrator orchestrator;
    public PaymentNotificationScheduler(PaymentStore store, PaymentOrchestrator orchestrator) {
        this.store = store; this.orchestrator = orchestrator;
    }

    @Scheduled(fixedDelayString = "${payment.notification-scan-delay:10000}")
    public void retryBookingNotifications() {
        for (PaymentStore.PaymentView payment : store.unnotified()) {
            try { orchestrator.retryNotification(payment); }
            catch (RuntimeException exception) { log.warn("Booking notification retry failed for payment {}", payment.paymentId()); }
        }
    }
}
