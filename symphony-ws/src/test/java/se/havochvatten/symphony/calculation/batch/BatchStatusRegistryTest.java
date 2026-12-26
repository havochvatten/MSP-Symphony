package se.havochvatten.symphony.calculation.batch;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BatchStatusRegistryTest {
    private BatchStatusRegistry<String> reg;
    /** What each connection received, in order. */
    private Map<String, List<String>> sent;
    private BiConsumer<String, String> sender;

    @Before
    public void setUp() {
        reg = new BatchStatusRegistry<>();
        sent = new ConcurrentHashMap<>();
        sender = (connection, message) ->
            sent.computeIfAbsent(connection, c -> Collections.synchronizedList(new ArrayList<>())).add(message);
    }

    private List<String> received(String connection) {
        return sent.getOrDefault(connection, List.of());
    }

    @Test
    public void sendReachesOnlyConnectionsOfThatBatch() {
        reg.register(1, "a", sender);
        reg.register(2, "b", sender);

        reg.send(1, "m", sender);

        assertEquals(Map.of("a", List.of("m")), sent);
    }

    @Test
    public void unregisteredConnectionGetsNothing() {
        reg.register(1, "a", sender);
        reg.unregister(1, "a");

        reg.send(1, "m", sender);

        assertTrue(sent.isEmpty());
    }

    @Test
    public void failingSenderDoesNotStopOthers() {
        reg.register(1, "bad", sender);
        reg.register(1, "ok", sender);

        reg.send(1, "m", (c, m) -> {
            if (c.equals("bad"))
                throw new RuntimeException("closed");
            sender.accept(c, m);
        });

        assertEquals(Map.of("ok", List.of("m")), sent);
    }

    @Test
    public void senderThatUnregistersItsConnectionDoesNotStopOthers() {
        reg.register(1, "closing", sender);
        reg.register(1, "ok", sender);

        reg.send(1, "m", (c, m) -> {
            if (c.equals("closing"))
                reg.unregister(1, c);
            else
                sender.accept(c, m);
        });

        assertEquals(Map.of("ok", List.of("m")), sent);
    }

    @Test
    public void sendToBatchWithoutListenersReachesNobody() {
        reg.send(7, "m", sender);

        assertTrue(sent.isEmpty());
    }

    @Test
    public void lateConnectionGetsTheLastMessageOfItsBatch() {
        reg.send(1, "first", sender);
        reg.send(1, "second", sender);

        reg.register(1, "late", sender);

        assertEquals(List.of("second"), received("late"));
    }

    @Test
    public void connectionBeforeAnyMessageGetsNothingOnRegister() {
        reg.register(1, "early", sender);

        assertTrue(sent.isEmpty());
    }

    @Test
    public void lastMessageOfAnotherBatchIsNotReplayed() {
        reg.send(2, "other", sender);

        reg.register(1, "a", sender);

        assertTrue(sent.isEmpty());
    }

    @Test
    public void lateConnectionGetsTheLastThenTheNextInOrder() {
        reg.send(1, "last", sender);

        reg.register(1, "late", sender);
        reg.send(1, "next", sender);

        assertEquals(List.of("last", "next"), received("late"));
    }

    @Test
    public void forgottenBatchIsNotReplayed() {
        reg.send(1, "final", sender);

        reg.forget(1);
        reg.register(1, "late", sender);

        assertTrue(sent.isEmpty());
    }

    @Test
    public void unregisterKeepsTheLastMessageForTheNextConnection() {
        reg.register(1, "a", sender);
        reg.send(1, "m", sender);
        reg.unregister(1, "a");

        reg.register(1, "b", sender);

        assertEquals(List.of("m"), received("b"));
    }

    @Test
    public void connectionRegisteredDuringSendsGetsAGapFreeSuffix() throws Exception {
        final int n = 20_000;
        AtomicInteger published = new AtomicInteger();
        // The first delivery to the late connection is slow, so a replay that ran outside the lock would let
        // later messages overtake it
        BiConsumer<String, String> slowFirst = (connection, message) -> {
            if (connection.equals("late") && received("late").isEmpty())
                sleep(50);
            sender.accept(connection, message);
        };
        Thread publisher = new Thread(() -> {
            for (int i = 1; i <= n; i++) {
                reg.send(1, Integer.toString(i), slowFirst);
                published.set(i);
            }
        });
        publisher.start();
        // Register while the publisher is somewhere in the middle of its messages
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (published.get() < n / 4 && System.nanoTime() < deadline)
            Thread.onSpinWait();
        reg.register(1, "late", slowFirst);
        publisher.join(TimeUnit.SECONDS.toMillis(30));
        assertFalse("publisher did not finish", publisher.isAlive());

        List<String> got = new ArrayList<>(received("late"));
        assertFalse("the late connection got nothing, not even the final message", got.isEmpty());
        int first = Integer.parseInt(got.get(0));
        assertTrue("registered mid-stream, the first message it gets is not the very first", first > 1);
        for (int i = 0; i < got.size(); i++)
            assertEquals("message " + i + " of the late connection", Integer.toString(first + i), got.get(i));
        assertEquals("the suffix ends with the last message", Integer.toString(n), got.get(got.size() - 1));
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
