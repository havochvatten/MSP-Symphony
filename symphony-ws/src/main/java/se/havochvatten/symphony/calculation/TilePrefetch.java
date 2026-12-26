package se.havochvatten.symphony.calculation;

import javax.media.jai.JAI;
import javax.media.jai.PlanarImage;
import javax.media.jai.TileScheduler;
import java.awt.image.Raster;

/**
 * Computes all tiles of an image without leaving other calculations asleep.
 * <p>
 * Every blocking {@link PlanarImage#getTiles()} waits on the monitor of JAI's one tile scheduler per JVM, and a worker
 * that finishes a job wakes a single waiting thread with {@code notify()}. With several threads waiting, that can be
 * a thread whose own job is not done. It goes back to sleep, and the thread whose job is done waits until some later
 * job happens to wake it, possibly forever. Therefore each caller wakes all waiting threads when it leaves. A thread
 * that is woken too early checks its job and goes on waiting.
 * <p>
 * Two limits remain. While other calculations are running, a finished one can still sleep for a while, until a later
 * job or the next caller that leaves wakes it. And if a tile throws an {@link Error}, JAI never marks that job as done:
 * the calling thread waits for good. It can also take a wake-up meant for another thread, which then waits until the
 * next caller leaves, without any limit if no other calculation comes.
 * <p>
 * This is a static helper and not an interceptor, because an interceptor does not apply when a bean calls a method on
 * itself. The wake-up must not depend on where the call comes from.
 */
public final class TilePrefetch {
    private TilePrefetch() {
    }

    /** Use this instead of {@link PlanarImage#getTiles()}, which can leave other threads waiting for finished jobs. */
    public static Raster[] computeAllTiles(PlanarImage image) {
        TileScheduler scheduler = JAI.getDefaultInstance().getTileScheduler();
        try {
            return image.getTiles();
        } finally {
            synchronized (scheduler) {
                scheduler.notifyAll();
            }
        }
    }
}
