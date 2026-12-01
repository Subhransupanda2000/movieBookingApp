package com.screenhouse.payment.application;

import java.math.BigDecimal;
import java.util.UUID;

public interface PaymentProvider {
    ProviderResult charge(UUID paymentId, BigDecimal amount, String currency);
    record ProviderResult(Outcome outcome, String reference, String message) { }
    enum Outcome { PROCESSING, SUCCEEDED, FAILED }
}
