package se.havochvatten.symphony.calculation.batch;

import jakarta.websocket.OnClose;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.PathParam;
import jakarta.websocket.server.ServerEndpoint;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Pushes the progress of a batch calculation to the browsers listening to that batch. The batch
 * runs in-process and publishes through {@link #send}; nothing is relayed between connections.
 */
@ServerEndpoint("/batch-status/{batchId}")
public class BatchStatusEndpoint {
    private static final BatchStatusRegistry<Session> REGISTRY = new BatchStatusRegistry<>();

    @OnOpen
    public void onOpen(Session session, @PathParam("batchId") int batchId) {
        REGISTRY.register(batchId, session);
    }

    @OnClose
    public void onClose(Session session) {
        REGISTRY.unregister(session);
    }

    static void send(int batchId, String json) {
        REGISTRY.send(batchId, json, BatchStatusEndpoint::sendText);
    }

    private static void sendText(Session session, String json) {
        try {
            synchronized (session) {
                session.getBasicRemote().sendText(json);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
