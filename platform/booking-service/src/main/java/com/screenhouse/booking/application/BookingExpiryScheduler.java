package com.screenhouse.booking.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BookingExpiryScheduler {
    private final BookingStore store;
    public BookingExpiryScheduler(BookingStore store) { this.store = store; }
    @Scheduled(fixedDelayString = "${booking.expiry-scan-delay:10000}")
    public void expirePendingBookings() { store.expireDueBookings(); }
}
