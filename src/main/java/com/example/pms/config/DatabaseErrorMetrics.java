package com.example.pms.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Records database-originated failures at the persistence boundary. */
@Component
public class DatabaseErrorMetrics {
    private final Counter databaseErrors;

    public DatabaseErrorMetrics(MeterRegistry registry) {
        this.databaseErrors = Counter.builder("database.errors")
                .description("Database operation failures")
                .tag("source", "spring_data")
                .register(registry);
    }

    @org.aspectj.lang.annotation.AfterThrowing(
            pointcut = "execution(* com.example.pms..repository..*(..))",
            throwing = "failure")
    public void recordRepositoryFailure(Throwable failure) {
        if (hasDatabaseCause(failure)) {
            countOnceForCurrentTransaction();
        }
    }

    private boolean hasDatabaseCause(Throwable failure) {
        for (Throwable cause = failure; cause != null && cause.getCause() != cause; cause = cause.getCause()) {
            if (cause instanceof DataAccessException || cause instanceof java.sql.SQLException) return true;
        }
        return false;
    }

    private void countOnceForCurrentTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            String marker = DatabaseErrorMetrics.class.getName();
            if (TransactionSynchronizationManager.getResource(marker) != null) return;
            TransactionSynchronizationManager.bindResource(marker, Boolean.TRUE);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (TransactionSynchronizationManager.hasResource(marker))
                        TransactionSynchronizationManager.unbindResource(marker);
                }
            });
        }
        databaseErrors.increment();
    }
}
