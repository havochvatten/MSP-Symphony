package se.havochvatten.symphony.quarkus;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.geotools.coverage.grid.GridCoverage2D;
import org.geotools.coverage.grid.GridGeometry2D;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.opengis.coverage.Coverage;
import se.havochvatten.symphony.calculation.Operations;
import se.havochvatten.symphony.exception.SerializedAccessTimeoutException;

import java.awt.image.RenderedImage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Operations shares one coverage processor between all callers, so its calls run one at a time, as under the EJB
 * singleton's write lock, and a caller gives up after waiting 5 s. The first call is held inside the operation by a
 * coverage that blocks when the operation first reads it.
 */
@QuarkusTest
class OperationsSerializedTest {

    @Inject
    Operations operations;

    private ExecutorService pool;
    private RenderedImage image;

    @BeforeEach
    void setUp() throws Exception {
        pool = Executors.newFixedThreadPool(2);
        image = Rasters.image("unittest/unit100-2x2.tif");
    }

    @AfterEach
    void tearDown() {
        pool.shutdownNow();
    }

    @Test
    void secondCallWaitsForTheFirst() throws Exception {
        var released = new AtomicBoolean();
        var held = new HeldCoverage(coverage());
        Future<Coverage> first = pool.submit(() -> operations.subtract(held, coverage()));
        assertTrue(held.entered.await(10, TimeUnit.SECONDS), "the first call never reached the operation");

        var enteredAfterRelease = new AtomicBoolean();
        var watched = new WatchedCoverage(coverage(), () -> enteredAfterRelease.set(released.get()));
        Future<Coverage> second = pool.submit(() -> operations.subtract(watched, coverage()));

        assertThrows(TimeoutException.class, () -> second.get(1, TimeUnit.SECONDS));
        assertFalse(first.isDone());
        released.set(true);
        held.release.countDown();

        assertNotNull(first.get(10, TimeUnit.SECONDS));
        assertNotNull(second.get(10, TimeUnit.SECONDS));
        assertTrue(enteredAfterRelease.get(), "the second call ran its operation before the first had finished");
    }

    @Test
    void callerGivesUpAfterFiveSeconds() throws Exception {
        var held = new HeldCoverage(coverage());
        Future<Coverage> first = pool.submit(() -> operations.subtract(held, coverage()));
        assertTrue(held.entered.await(10, TimeUnit.SECONDS), "the first call never reached the operation");

        try {
            long start = System.nanoTime();
            Future<Coverage> third = pool.submit(() -> operations.subtract(coverage(), coverage()));
            ExecutionException failure = assertThrows(ExecutionException.class, () -> third.get(15, TimeUnit.SECONDS));
            long waitedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

            assertInstanceOf(SerializedAccessTimeoutException.class, failure.getCause());
            assertTrue(waitedMs >= 4_500 && waitedMs < 10_000, "waited " + waitedMs + " ms");
        } finally {
            held.release.countDown();
        }
        assertNotNull(first.get(10, TimeUnit.SECONDS));
    }

    private GridCoverage2D coverage() throws Exception {
        return Rasters.coverage("layer", image);
    }

    /** Runs a hook the first time an operation reads the coverage's image or grid geometry. */
    private static class WatchedCoverage extends GridCoverage2D {
        private final AtomicBoolean seen = new AtomicBoolean();
        private final Runnable onFirstRead;

        WatchedCoverage(GridCoverage2D coverage, Runnable onFirstRead) {
            super(coverage.getName().toString(), coverage);
            this.onFirstRead = onFirstRead;
        }

        @Override
        public RenderedImage getRenderedImage() {
            firstRead();
            return super.getRenderedImage();
        }

        @Override
        public GridGeometry2D getGridGeometry() {
            firstRead();
            return super.getGridGeometry();
        }

        private void firstRead() {
            // The superclass constructor may call the getters before onFirstRead is set.
            if (onFirstRead != null && seen.compareAndSet(false, true))
                onFirstRead.run();
        }
    }

    /** Blocks the operation that first reads it until {@link #release} is counted down. */
    private static class HeldCoverage extends WatchedCoverage {
        final CountDownLatch entered;
        final CountDownLatch release;

        HeldCoverage(GridCoverage2D coverage) {
            this(coverage, new CountDownLatch(1), new CountDownLatch(1));
        }

        private HeldCoverage(GridCoverage2D coverage, CountDownLatch entered, CountDownLatch release) {
            super(coverage, () -> {
                entered.countDown();
                try {
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            this.entered = entered;
            this.release = release;
        }
    }
}
