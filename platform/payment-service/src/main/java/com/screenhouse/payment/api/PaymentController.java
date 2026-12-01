package com.screenhouse.payment.api;

import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import com.screenhouse.payment.application.PaymentOrchestrator;
import com.screenhouse.payment.application.PaymentStore;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PaymentController {
    private final PaymentOrchestrator orchestrator;
    private final PaymentStore store;
    public PaymentController(PaymentOrchestrator orchestrator, PaymentStore store) { this.orchestrator = orchestrator; this.store = store; }

    @PostMapping("/api/v1/payments/initiate")
    ResponseEntity<Envelope<PaymentStore.PaymentView>> initiate(@AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key") String idempotencyKey, @Valid @RequestBody InitiateRequest request) {
        PaymentStore.PaymentView payment = orchestrator.initiate(UUID.fromString(jwt.getSubject()), request.bookingId(), idempotencyKey);
        HttpStatus status = "PROCESSING".equals(payment.status()) ? HttpStatus.ACCEPTED : HttpStatus.OK;
        return ResponseEntity.status(status).body(new Envelope<>(payment));
    }

    @GetMapping("/api/v1/payments/{paymentId}")
    Envelope<PaymentStore.PaymentView> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID paymentId) {
        return new Envelope<>(store.getOwned(paymentId, UUID.fromString(jwt.getSubject())));
    }

    @PostMapping("/api/v1/payments/webhook")
    Envelope<PaymentStore.PaymentView> webhook(@RequestHeader("X-Provider-Signature") String signature,
            @RequestBody byte[] rawBody) {
        return new Envelope<>(orchestrator.webhook(rawBody, signature));
    }

    public record InitiateRequest(@NotNull UUID bookingId) { }
    public record Envelope<T>(T data) { }
}
