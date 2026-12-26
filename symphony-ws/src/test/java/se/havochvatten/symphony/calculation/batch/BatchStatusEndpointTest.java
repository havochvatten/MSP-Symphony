package se.havochvatten.symphony.calculation.batch;

import io.quarkus.websockets.next.WebSocketConnection;
import io.smallrye.mutiny.TimeoutException;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BatchStatusEndpointTest {

    /**
     * A client that takes no data holds the batch thread, and the lock of its batch, for at most 10 s. The sender
     * then starts closing the connection without waiting for the close, and fails, so the registry moves on. Only a
     * wait of 10 s times out here, after a real but shorter one. Any other wait returns as if the text was sent.
     */
    @Test
    @SuppressWarnings("unchecked")
    void sendToAStuckClientGivesUpAfterTenSecondsAndClosesIt() {
        var closing = new CountDownLatch(1);
        WebSocketConnection stuck = mock(WebSocketConnection.class);
        Uni<Void> sending = mock(Uni.class);
        UniAwait<Void> wait = mock(UniAwait.class);
        when(stuck.sendText(anyString())).thenReturn(sending);
        when(sending.await()).thenReturn(wait);
        when(wait.atMost(Duration.ofSeconds(10)))
            .thenAnswer(call -> Uni.createFrom().nothing().await().atMost(Duration.ofMillis(10)));
        when(stuck.close()).thenReturn(Uni.createFrom().emitter(never -> closing.countDown()));

        assertTimeoutPreemptively(Duration.ofSeconds(5),
            () -> assertThrows(TimeoutException.class, () -> BatchStatusEndpoint.send(stuck, "status")));

        assertEquals(0, closing.getCount(), "the connection was not closed");
    }

    /** Every send that fails is logged with its stack trace, and a batch publishes one status per scenario or area. */
    @Test
    void sendToAClosedConnectionDoesNothing() {
        WebSocketConnection closed = mock(WebSocketConnection.class);
        when(closed.isClosed()).thenReturn(true);
        when(closed.sendText(anyString())).thenReturn(Uni.createFrom().failure(new IllegalStateException("closed")));

        assertDoesNotThrow(() -> BatchStatusEndpoint.send(closed, "status"));

        verify(closed, never()).sendText(anyString());
    }

    @Test
    void closeOfAPathThatIsNoBatchIdDoesNotThrow() {
        WebSocketConnection connection = mock(WebSocketConnection.class);
        when(connection.pathParam("batchId")).thenReturn("abc");

        assertDoesNotThrow(() -> new BatchStatusEndpoint().onClose(connection));
    }
}
