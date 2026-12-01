package com.screenhouse.inventory.inventory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HoldExpiryScheduler {
    private final InventoryService inventory;
    public HoldExpiryScheduler(InventoryService inventory) { this.inventory = inventory; }
    @Scheduled(fixedDelayString = "${inventory.expiry-scan-delay:10000}")
    public void releaseExpiredHolds() { inventory.expireDueHolds(); }
}
