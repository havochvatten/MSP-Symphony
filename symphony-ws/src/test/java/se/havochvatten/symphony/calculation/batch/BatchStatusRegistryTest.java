package se.havochvatten.symphony.calculation.batch;

import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BatchStatusRegistryTest {
    private BatchStatusRegistry<String> reg;
    private Map<String, String> sent;

    @Before
    public void setUp() {
        reg = new BatchStatusRegistry<>();
        sent = new HashMap<>();
    }

    @Test
    public void sendReachesOnlyConnectionsOfThatBatch() {
        reg.register(1, "a");
        reg.register(2, "b");

        reg.send(1, "m", sent::put);

        assertEquals(Map.of("a", "m"), sent);
    }

    @Test
    public void unregisteredConnectionGetsNothing() {
        reg.register(1, "a");
        reg.unregister("a");

        reg.send(1, "m", sent::put);

        assertTrue(sent.isEmpty());
    }

    @Test
    public void failingSenderDoesNotStopOthers() {
        reg.register(1, "bad");
        reg.register(1, "ok");

        reg.send(1, "m", (c, m) -> {
            if (c.equals("bad"))
                throw new RuntimeException("closed");
            sent.put(c, m);
        });

        assertEquals(Map.of("ok", "m"), sent);
    }

    @Test
    public void sendToBatchWithoutListenersIsANoOp() {
        reg.send(7, "m", sent::put);

        assertTrue(sent.isEmpty());
    }
}
