package se.havochvatten.symphony.calculation.batch;

import io.quarkus.websockets.next.OnClose;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import io.smallrye.mutiny.TimeoutException;

import java.time.Duration;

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
    /** The longest one send waits for its client. */
    private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);
    private static final BatchStatusRegistry<WebSocketConnection> REGISTRY = new BatchStatusRegistry<>();

    @OnOpen
    public void onOpen(WebSocketConnection connection) {
        REGISTRY.register(Integer.parseInt(connection.pathParam("batchId")), connection, BatchStatusEndpoint::send);
    }

    @OnClose
    public void onClose(WebSocketConnection connection) {
        int batchId;
        try {
            batchId = Integer.parseInt(connection.pathParam("batchId"));
        } catch (NumberFormatException e) {
            return; // not a batch, so never registered
        }
        REGISTRY.unregister(batchId, connection);
    }

    /** Sends the status to the listeners of its batch and keeps it for those that connect later. */
    static void publish(int batchId, String status) {
        REGISTRY.send(batchId, status, BatchStatusEndpoint::send);
    }

    static void forget(int batchId) {
        REGISTRY.forget(batchId);
    }

    /**
     * Sends one status to one listener. Both the status on connect and the later ones go through here, so a client
     * that takes no data holds the batch thread and the lock of its batch for at most {@link #SEND_TIMEOUT}. Then the
     * connection is closed, without waiting for the close, and the send fails. A later send on that connection does
     * nothing: Vert.x marks the socket closed before it writes the close frame, and {@link #onClose} can come much later.
     */
    static void send(WebSocketConnection connection, String status) {
        if (connection.isClosed())
            return;
        try {
            connection.sendText(status).await().atMost(SEND_TIMEOUT);
        } catch (TimeoutException e) {
            connection.close().subscribe().with(closed -> { }, failure -> { }); // dead either way, @OnClose unregisters
            throw e;
        }
    }
}
