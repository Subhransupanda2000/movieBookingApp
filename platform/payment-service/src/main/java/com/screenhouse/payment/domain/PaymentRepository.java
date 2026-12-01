package com.screenhouse.payment.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.userId = :userId and payment.idempotencyKey = :key")
    Optional<Payment> findForUpdateByUserAndKey(@Param("userId") UUID userId, @Param("key") String key);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.providerReference = :reference")
    Optional<Payment> findForUpdateByProviderReference(@Param("reference") String reference);

    Optional<Payment> findByBookingId(UUID bookingId);
    Optional<Payment> findByPaymentIdAndUserId(UUID paymentId, UUID userId);
    Optional<Payment> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.paymentId = :paymentId")
    Optional<Payment> findForUpdateById(@Param("paymentId") UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.bookingNotifiedAt is null and payment.status in ('SUCCEEDED','FAILED') order by payment.updatedAt")
    List<Payment> lockUnnotified(Pageable pageable);
}
