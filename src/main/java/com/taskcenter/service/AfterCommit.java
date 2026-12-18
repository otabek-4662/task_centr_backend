package com.taskcenter.service;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

final class AfterCommit {
    private AfterCommit() {}

    static void publish(Runnable action) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException ignored) {
                    // A committed mutation must not look retryable when the broker is unavailable.
                    org.slf4j.LoggerFactory.getLogger(AfterCommit.class).warn("Broker delivery failed after commit");
                }
            }
        });
    }
}
