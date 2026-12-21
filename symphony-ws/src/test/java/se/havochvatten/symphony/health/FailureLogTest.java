package se.havochvatten.symphony.health;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.util.CapturedLog;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FailureLogTest {
    private static final int PROBES = 8;
    private static final int OUTAGES = 50;

    @RegisterExtension
    final CapturedLog log = new CapturedLog(FailureLogTest.class);

    private final FailureLog failures = new FailureLog(LoggerFactory.getLogger(FailureLogTest.class));

    /** The probes of an outage start together, and every one of them is logged, but only one with the stack trace. */
    @Test
    void probesAtTheSameTimeLogOneStackTrace() throws Exception {
        var cause = new IllegalStateException("down");
        var start = new CyclicBarrier(PROBES);
        ExecutorService pool = Executors.newFixedThreadPool(PROBES);
        try {
            for (int outage = 1; outage <= OUTAGES; outage++) {
                List<Future<?>> probes = new ArrayList<>();
                for (int probe = 0; probe < PROBES; probe++)
                    probes.add(pool.submit(() -> {
                        start.await(10, TimeUnit.SECONDS);
                        failures.failed("Not ready", cause);
                        return null;
                    }));
                for (Future<?> probe : probes)
                    probe.get(10, TimeUnit.SECONDS);
                failures.succeeded();

                assertEquals(PROBES * outage, log.records().size());
                assertEquals(outage, log.causes().stream().filter(Objects::nonNull).count());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /** The server errors of PostgreSQL can have their details and hints on lines of their own. */
    @Test
    void repeatedFailureIsOneLineAlsoWithLineBreaksInTheMessage() {
        var cause = new IllegalStateException("too many clients\n  Hint: try later");

        failures.failed("Not ready", cause);
        failures.failed("Not ready", cause);

        assertEquals("Not ready: java.lang.IllegalStateException: too many clients", log.records().get(1).getMessage());
    }
}
