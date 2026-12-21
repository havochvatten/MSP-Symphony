package se.havochvatten.symphony.calculation.batch;

import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;

/**
 * Pushes the progress of a batch calculation to the browsers listening to that batch. The batch
 * runs in-process and publishes through {@link WebSocketBatchStatusPublisher}; nothing is relayed between
 * connections. A browser that connects gets the last status of its batch at once, see {@link BatchStatusRegistry}.
 * <p>
 * The callbacks return void and are not {@code @NonBlocking}, so they run on a worker thread. They must not move to
 * the event loop: the registry sends under a per-batch lock, so a callback there could wait for the lock while the
 * batch thread holds it and waits for its own send, which needs that event loop.
 */
@WebSocket(path = "/batch-status/{batchId}")
public class BatchStatusEndpoint {
    static final BatchStatusRegistry<WebSocketConnection> REGISTRY = new BatchStatusRegistry<>();

    @OnOpen
    public void onOpen(WebSocketConnection connection) {
        int batchId = Integer.parseInt(connection.pathParam("batchId"));
        REGISTRY.register(batchId, connection, (c, json) -> c.sendTextAndAwait(json));
    }

    @OnClose
    public void onClose(WebSocketConnection connection) {
        REGISTRY.unregister(connection);
    }
}
