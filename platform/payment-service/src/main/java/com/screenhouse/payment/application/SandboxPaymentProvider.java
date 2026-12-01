package com.screenhouse.payment.application;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class SandboxPaymentProvider implements PaymentProvider {
    private final Outcome outcome;
    public SandboxPaymentProvider(@Value("${payment.sandbox.outcome:SUCCEEDED}") String configuredOutcome) {
        try { this.outcome = Outcome.valueOf(configuredOutcome.toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException exception) { throw new IllegalStateException("PAYMENT_SANDBOX_OUTCOME must be PROCESSING, SUCCEEDED, or FAILED"); }
    }

    @Override
    public ProviderResult charge(UUID paymentId, BigDecimal amount, String currency) {
        String reference = "sandbox-" + UUID.nameUUIDFromBytes(paymentId.toString().getBytes(StandardCharsets.UTF_8));
        return new ProviderResult(outcome, reference, switch (outcome) {
            case SUCCEEDED -> "Sandbox payment authorized";
            case FAILED -> "Sandbox payment declined";
            case PROCESSING -> "Sandbox payment is pending provider confirmation";
        });
    }
}
