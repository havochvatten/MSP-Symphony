package se.havochvatten.symphony.calculation.batch;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BatchCalculationRunnerTest {
    private static final int WAIT_SECONDS = 10;

    /** A processor that reports when it has started and then waits to be released. */
    private static class BlockingProcessor extends BatchCalculationProcessor {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final boolean fail;
        volatile BooleanSupplier cancelled;
        /** The cancel supplier of every batch that has started, by batch id. */
        final Map<Integer, BooleanSupplier> cancelledById = new ConcurrentHashMap<>();

        BlockingProcessor(boolean fail) {
            this.fail = fail;
        }

        @Override
        public void process(int batchCalculationId, BooleanSupplier cancelled) {
            this.cancelled = cancelled;
            cancelledById.put(batchCalculationId, cancelled);
            started.countDown();
            await(release);
            if (fail)
                throw new IllegalStateException("calculation failed");
        }
    }

    private BlockingProcessor processor;
    private BatchCalculationRunner runner;

    @Before
    public void setUp() {
        processor = new BlockingProcessor(false);
        runner = new BatchCalculationRunner(processor, 2);
    }

    @After
    public void tearDown() throws InterruptedException {
        processor.release.countDown();
        awaitTrue(() -> !runner.isRunning(1) && !runner.isRunning(2));
        runner.shutdown();
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue("timed out", latch.await(WAIT_SECONDS, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void awaitTrue(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline)
                throw new AssertionError("condition not met in time");
            Thread.sleep(10);
        }
    }

    @Test
    public void isRunningWhileProcessing() {
        runner.onQueued(new BatchCalculationQueued(1));
        await(processor.started);

        assertTrue(runner.isRunning(1));
        assertFalse(runner.isRunning(2));
    }

    @Test
    public void cancelSetsTheFlagSeenByTheProcessor() {
        runner.onQueued(new BatchCalculationQueued(1));
        await(processor.started);
        assertFalse(processor.cancelled.getAsBoolean());

        assertTrue(runner.cancel(1));
        processor.release.countDown();

        assertTrue(processor.cancelled.getAsBoolean());
    }

    @Test
    public void cancelOfUnknownBatchReturnsFalse() {
        assertFalse(runner.cancel(42));
    }

    @Test
    public void cancelAffectsOnlyThatBatch() throws InterruptedException {
        runner.onQueued(new BatchCalculationQueued(1));
        runner.onQueued(new BatchCalculationQueued(2));
        awaitTrue(() -> processor.cancelledById.size() == 2);

        assertTrue(runner.cancel(1));

        assertTrue(processor.cancelledById.get(1).getAsBoolean());
        assertFalse(processor.cancelledById.get(2).getAsBoolean());
    }

    @Test
    public void notRunningAfterCompletion() throws InterruptedException {
        runner.onQueued(new BatchCalculationQueued(1));
        await(processor.started);

        processor.release.countDown();

        awaitTrue(() -> !runner.isRunning(1));
    }

    @Test
    public void processorExceptionStillClearsRunningState() throws InterruptedException {
        processor = new BlockingProcessor(true);
        runner.shutdown();
        runner = new BatchCalculationRunner(processor, 2);
        runner.onQueued(new BatchCalculationQueued(1));
        await(processor.started);
        assertTrue(runner.isRunning(1));

        processor.release.countDown();

        awaitTrue(() -> !runner.isRunning(1));
        assertFalse(runner.cancel(1));
    }
}
