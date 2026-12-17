package se.havochvatten.symphony.calculation.batch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * The connections listening to the progress of each batch calculation.
 * <p>
 * A message reaches only the connections registered for its batch, and every message reaches all
 * of them. Nothing is replayed to a connection that registers later, and nothing is kept across
 * a restart.
 *
 * @param <C> the connection type (a WebSocket session)
 */
public final class BatchStatusRegistry<C> {
    private static final Logger LOG = LoggerFactory.getLogger(BatchStatusRegistry.class);

    private final Map<Integer, Set<C>> connectionsByBatch = new ConcurrentHashMap<>();

    public void register(int batchId, C connection) {
        connectionsByBatch.compute(batchId, (id, connections) -> {
            Set<C> updated = connections == null ? ConcurrentHashMap.newKeySet() : connections;
            updated.add(connection);
            return updated;
        });
    }

    public void unregister(C connection) {
        for (Integer batchId : connectionsByBatch.keySet()) {
            connectionsByBatch.computeIfPresent(batchId, (id, connections) -> {
                connections.remove(connection);
                return connections.isEmpty() ? null : connections;
            });
        }
    }

    /** A sender that throws is logged and skipped, so one dead connection does not stop the rest. */
    public void send(int batchId, String message, BiConsumer<C, String> sender) {
        Set<C> connections = connectionsByBatch.get(batchId);
        if (connections == null)
            return;
        for (C connection : connections) {
            try {
                sender.accept(connection, message);
            } catch (RuntimeException e) {
                LOG.warn("Could not send batch status for batch {} to a listener", batchId, e);
            }
        }
    }
}
