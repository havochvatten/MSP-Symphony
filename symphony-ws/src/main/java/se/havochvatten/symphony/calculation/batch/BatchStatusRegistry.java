package se.havochvatten.symphony.calculation.batch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * The connections listening to the progress of each batch calculation, and the last message of each batch.
 * <p>
 * A message reaches only the connections registered for its batch, and every message reaches all of them.
 * The last message of a batch is kept even when nobody listens, and a connection that registers gets it at
 * once: the batch can publish before the browser has had a chance to connect, and a status is a full
 * snapshot, so the last one is all a late listener needs. Registering and sending take the same lock per
 * batch, so a connection gets the last message and then every later one, in order, exactly once.
 * <p>
 * The last message is forgotten when the batch entry is deleted ({@link #forget}), so what is kept is
 * bounded by the batches not deleted since the start. Nothing is kept across a restart.
 *
 * @param <C> the connection type (a WebSocket session)
 */
public final class BatchStatusRegistry<C> {
    private static final Logger LOG = LoggerFactory.getLogger(BatchStatusRegistry.class);

    /** The listeners and the last message of one batch. Guarded by its own monitor. */
    private static final class Batch<C> {
        final Set<C> connections = new LinkedHashSet<>();
        String last;
    }

    private final Map<Integer, Batch<C>> batches = new ConcurrentHashMap<>();

    /** Adds the connection to its batch and sends it the last message of the batch, if there is one. */
    public void register(int batchId, C connection, BiConsumer<C, String> sender) {
        while (true) {
            Batch<C> batch = batches.computeIfAbsent(batchId, id -> new Batch<>());
            synchronized (batch) {
                if (batches.get(batchId) != batch)
                    continue; // removed meanwhile, take the current one
                batch.connections.add(connection);
                if (batch.last != null)
                    deliver(batchId, connection, batch.last, sender);
                return;
            }
        }
    }

    public void unregister(int batchId, C connection) {
        Batch<C> batch = batches.get(batchId);
        if (batch == null)
            return;
        synchronized (batch) {
            if (batch.connections.remove(connection) && batch.connections.isEmpty() && batch.last == null)
                batches.remove(batchId, batch);
        }
    }

    /**
     * Keeps the message as the last of its batch and sends it to every connection of the batch. A sender that
     * throws is logged and skipped, so one dead connection does not stop the rest.
     */
    public void send(int batchId, String message, BiConsumer<C, String> sender) {
        while (true) {
            Batch<C> batch = batches.computeIfAbsent(batchId, id -> new Batch<>());
            synchronized (batch) {
                if (batches.get(batchId) != batch)
                    continue; // removed meanwhile, take the current one
                batch.last = message;
                // Over a copy, so a sender that unregisters a connection does not break the loop
                for (C connection : List.copyOf(batch.connections))
                    deliver(batchId, connection, message, sender);
                return;
            }
        }
    }

    /** Drops the last message and the connections of a batch whose entry is deleted. */
    public void forget(int batchId) {
        Batch<C> batch = batches.get(batchId);
        if (batch == null)
            return;
        synchronized (batch) {
            batches.remove(batchId, batch);
        }
    }

    private static <C> void deliver(int batchId, C connection, String message, BiConsumer<C, String> sender) {
        try {
            sender.accept(connection, message);
        } catch (RuntimeException e) {
            LOG.warn("Could not send batch status for batch {} to a listener", batchId, e);
        }
    }
}
