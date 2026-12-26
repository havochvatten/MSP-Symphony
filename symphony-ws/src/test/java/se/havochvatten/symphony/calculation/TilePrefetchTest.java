package se.havochvatten.symphony.calculation;

import it.geosolutions.jaiext.algebra.AlgebraDescriptor;
import it.geosolutions.jaiext.algebra.constant.OperationConstDescriptor;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import javax.media.jai.ImageLayout;
import javax.media.jai.JAI;
import javax.media.jai.PlanarImage;
import javax.media.jai.operator.ConstantDescriptor;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.awt.image.RenderedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * A thread that waits for JAI tiles cannot be interrupted. All threads here are therefore daemon threads, and every
 * wait for them has a time limit.
 */
public class TilePrefetchTest {
    private static final int THREADS = 16;
    private static final int ROUNDS = 25;
    private static final long DEADLINE_SECONDS = 10;
    private static final int WAITING_THREADS = 3;
    private static final int IMAGE_SIZE = 2048;
    private static final int TILE_SIZE = 256;

    private static int originalParallelism;
    private static long originalCacheCapacity;

    @BeforeClass
    public static void configureJaiAsInProduction() {
        originalParallelism = JAI.getDefaultInstance().getTileScheduler().getParallelism();
        originalCacheCapacity = JAI.getDefaultInstance().getTileCache().getMemoryCapacity();
        JaiSetup.ensureRegistered();
        JaiSetup.configureTileCache(256);
    }

    @AfterClass
    public static void restoreJai() {
        JAI.getDefaultInstance().getTileScheduler().setParallelism(originalParallelism);
        JAI.getDefaultInstance().getTileCache().setMemoryCapacity(originalCacheCapacity);
    }

    /** All threads start a round together, so that no later round can wake a thread that missed its wake-up. */
    @Test(timeout = 180_000)
    public void concurrentPrefetchesAllComplete() throws Exception {
        ExecutorService executor = daemonThreads(THREADS);
        for (int round = 1; round <= ROUNDS; round++) {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(DEADLINE_SECONDS);
            List<Future<Raster[]>> prefetches = new ArrayList<>();
            for (int prefetch = 1; prefetch <= THREADS; prefetch++) {
                prefetches.add(executor.submit(() -> TilePrefetch.computeAllTiles(newConstantImage())));
            }
            List<String> missed = new ArrayList<>();
            for (int prefetch = 1; prefetch <= THREADS; prefetch++) {
                try {
                    prefetches.get(prefetch - 1).get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                } catch (TimeoutException e) {
                    missed.add("prefetch " + prefetch);
                }
            }
            assertTrue("No tiles within " + DEADLINE_SECONDS + " s in round " + round + ": " + missed,
                missed.isEmpty());
        }
        executor.shutdown();
    }

    @Test(timeout = 60_000)
    public void returnsEveryTileWithTheImagesData() {
        PlanarImage image = addOne(gradient());

        Raster[] tiles = TilePrefetch.computeAllTiles(image);

        assertEquals(image.getNumXTiles() * image.getNumYTiles(), tiles.length);
        Raster data = image.getData();
        for (int i = 0; i < tiles.length; i++) {
            Rectangle bounds = image.getTileRect(image.getMinTileX() + i % image.getNumXTiles(),
                image.getMinTileY() + i / image.getNumXTiles());
            assertEquals(bounds, tiles[i].getBounds());
            assertArrayEquals("tile " + i, pixels(data, bounds), pixels(tiles[i], bounds));
        }
    }

    /** The image schedules no job, so only the helper itself can wake the waiting threads. */
    @Test(timeout = 60_000)
    public void wakesEveryWaitingThread() throws Exception {
        assertWakesEveryWaitingThread(
            () -> TilePrefetch.computeAllTiles(PlanarImage.wrapRenderedImage(gradient())));
    }

    @Test(timeout = 60_000)
    public void wakesEveryWaitingThreadWhenATileFails() throws Exception {
        assertWakesEveryWaitingThread(() -> {
            var failure = assertThrows(IllegalStateException.class,
                () -> TilePrefetch.computeAllTiles(new FailingImage()));
            assertEquals(FailingImage.MESSAGE, failure.getMessage());
        });
    }

    /** The threads wait much longer than the test does, so a wait that merely times out counts as not woken. */
    private static void assertWakesEveryWaitingThread(Runnable prefetch) throws InterruptedException {
        Object scheduler = JAI.getDefaultInstance().getTileScheduler();
        var woken = new CountDownLatch(WAITING_THREADS);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < WAITING_THREADS; i++) {
            var thread = new Thread(() -> {
                synchronized (scheduler) {
                    try {
                        scheduler.wait(TimeUnit.SECONDS.toMillis(50));
                        woken.countDown();
                    } catch (InterruptedException e) {
                        // The test has given up on this thread
                    }
                }
            });
            thread.setDaemon(true);
            thread.start();
            threads.add(thread);
        }
        try {
            while (!threads.stream().allMatch(thread -> thread.getState() == Thread.State.TIMED_WAITING)) {
                assertEquals("Threads waiting before the prefetch", WAITING_THREADS, woken.getCount());
                Thread.sleep(1);
            }

            prefetch.run();

            woken.await(5, TimeUnit.SECONDS);
            assertEquals("Threads still waiting", 0, woken.getCount());
        } finally {
            threads.forEach(Thread::interrupt);
        }
    }

    private static ExecutorService daemonThreads(int count) {
        return Executors.newFixedThreadPool(count, task -> {
            var thread = new Thread(task, "tile-prefetch-test");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** A new image each time: the tile cache knows nothing about it. */
    private static PlanarImage newConstantImage() {
        return addOne(ConstantDescriptor.create((float) IMAGE_SIZE, (float) IMAGE_SIZE, new Byte[]{1}, tiled()));
    }

    private static PlanarImage addOne(RenderedImage source) {
        return OperationConstDescriptor.create(source, new double[]{1}, AlgebraDescriptor.Operator.SUM, null, null, 0,
            tiled());
    }

    private static RenderedImage gradient() {
        var image = new BufferedImage(IMAGE_SIZE, IMAGE_SIZE, BufferedImage.TYPE_BYTE_GRAY);
        for (int y = 0; y < IMAGE_SIZE; y++) {
            for (int x = 0; x < IMAGE_SIZE; x++) {
                image.getRaster().setSample(x, y, 0, (x / 16 + y / 8) % 251);
            }
        }
        return image;
    }

    private static RenderingHints tiled() {
        return new RenderingHints(JAI.KEY_IMAGE_LAYOUT,
            new ImageLayout().setTileWidth(TILE_SIZE).setTileHeight(TILE_SIZE));
    }

    private static int[] pixels(Raster raster, Rectangle bounds) {
        return raster.getPixels(bounds.x, bounds.y, bounds.width, bounds.height, (int[]) null);
    }

    /** Computes its tiles in the calling thread, without the tile scheduler. */
    private static final class FailingImage extends PlanarImage {
        static final String MESSAGE = "This tile always fails";

        FailingImage() {
            super(new ImageLayout(gradient()), null, null);
        }

        @Override
        public Raster getTile(int tileX, int tileY) {
            throw new IllegalStateException(MESSAGE);
        }
    }
}
