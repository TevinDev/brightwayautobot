package za.co.brightway.platform.billing.service;

import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Ends trials and unpaid plans. Runs every few minutes, so a website is paused within minutes of its
 * trial ending. Safe to run on more than one instance: each step only acts on rows still in the old state.
 */
@Component
@EnableScheduling
public class BillingScheduler {

    private final BillingService billing;

    public BillingScheduler(BillingService billing) {
        this.billing = billing;
    }

    @Scheduled(initialDelay = 30_000, fixedDelay = 180_000)
    public void run() {
        billing.runLifecycle();
    }
}
