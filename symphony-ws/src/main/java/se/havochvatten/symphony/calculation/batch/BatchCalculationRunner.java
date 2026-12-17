package se.havochvatten.symphony.calculation.batch;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.service.PropertiesService;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runs queued batch calculations on a pool of threads, one task per batch, and knows which
 * batches are running and which of them have been asked to stop.
 * <p>
 * A batch starts once the transaction that queued it has committed, so the processor finds its
 * row. Nothing survives a restart: a batch that was running then simply never finishes.
 */
@ApplicationScoped
public class BatchCalculationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(BatchCalculationRunner.class);
    private static final int DEFAULT_THREADS = 10;

    @Inject
    PropertiesService properties;

    @Inject
    BatchCalculationProcessor processor;

    private ExecutorService pool;

    /** Cancel flag of every running batch, by batch id. */
    private final Map<Integer, AtomicBoolean> running = new ConcurrentHashMap<>();

    /** For CDI, which then calls {@link #init()}. */
    BatchCalculationRunner() {
    }

    /** For tests, which supply a processor and the pool size directly. */
    BatchCalculationRunner(BatchCalculationProcessor processor, int threads) {
        this.processor = processor;
        this.pool = newPool(threads);
    }

    @PostConstruct
    void init() {
        pool = newPool(properties.getPropertyAsInt("calc.batch.threads", DEFAULT_THREADS));
    }

    @PreDestroy
    void shutdown() {
        pool.shutdownNow();
    }

    private static ExecutorService newPool(int threads) {
        AtomicInteger count = new AtomicInteger();
        ThreadFactory factory = task -> {
            Thread thread = new Thread(task, "batch-calculation-" + count.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        return Executors.newFixedThreadPool(threads, factory);
    }

    public void onQueued(@Observes(during = TransactionPhase.AFTER_SUCCESS) BatchCalculationQueued event) {
        int id = event.batchCalculationId();
        AtomicBoolean cancelled = new AtomicBoolean();
        running.put(id, cancelled);
        try {
            pool.execute(() -> run(id, cancelled));
        } catch (RejectedExecutionException e) {
            running.remove(id);
            LOG.error("Batch calculation {} was not started, the runner is shut down", id, e);
        }
    }

    private void run(int id, AtomicBoolean cancelled) {
        try {
            processor.process(id, cancelled::get);
        } catch (Throwable t) {
            LOG.error("Batch calculation {} failed", id, t);
        } finally {
            running.remove(id);
        }
    }

    public boolean isRunning(int batchCalculationId) {
        return running.containsKey(batchCalculationId);
    }

    /** @return whether the batch was running, that is whether the cancellation reached anything */
    public boolean cancel(int batchCalculationId) {
        AtomicBoolean cancelled = running.get(batchCalculationId);
        if (cancelled == null)
            return false;
        cancelled.set(true);
        return true;
    }
}
