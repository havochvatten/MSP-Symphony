package se.havochvatten.symphony.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.util.function.Supplier;

/**
 * Runs a piece of work in a transaction of its own, suspending any transaction the caller has.
 * <p>
 * The interceptor only applies to a call that arrives from another bean, so a bean that needs a
 * transaction block must inject this class rather than call a method of its own.
 */
@ApplicationScoped
public class NewTransaction {
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public <T> T call(Supplier<T> work) {
        return work.get();
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void run(Runnable work) {
        work.run();
    }
}
