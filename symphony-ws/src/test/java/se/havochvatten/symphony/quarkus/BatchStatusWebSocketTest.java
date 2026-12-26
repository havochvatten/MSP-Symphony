package se.havochvatten.symphony.quarkus;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import se.havochvatten.symphony.calculation.batch.BatchCalculationProcessor;
import se.havochvatten.symphony.calculation.batch.BatchCalculationRunner;
import se.havochvatten.symphony.calculation.batch.BatchStatusPublisher;
import se.havochvatten.symphony.dto.BatchCalculationDto;
import se.havochvatten.symphony.entity.BatchCalculation;
import se.havochvatten.symphony.service.CalcService;
import se.havochvatten.symphony.util.CapturedLog;

import java.net.URI;
import java.net.URL;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The progress of a batch reaches the browsers listening to that batch over the WebSocket, without credentials, as
 * under WildFly. The batch status registry outlives each test, so every test first forgets the batch ids it uses.
 */
@QuarkusTest
class BatchStatusWebSocketTest {
    private static final int BATCH = 42;
    private static final int OTHER_BATCH = 43;
    private static final int LATE_BATCH = 44;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** The scenario that fails is logged with its stack trace. */
    @RegisterExtension
    final CapturedLog log = new CapturedLog(BatchCalculationProcessor.class);

    @TestHTTPResource("batch-status/")
    URL batchStatus;

    @Inject
    BatchStatusPublisher publisher;

    @Inject
    CalcService calcService;

    @Inject
    BatchCalculationRunner runner;

    @Inject
    EntityManager em;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<WebSocket> sockets = new ArrayList<>();

    @BeforeEach
    void forgetBatches() {
        forget();
    }

    @AfterEach
    void closeSockets() {
        sockets.forEach(WebSocket::abort);
        forget();
    }

    private void forget() {
        for (int batch : new int[]{BATCH, OTHER_BATCH, LATE_BATCH})
            publisher.forget(batch);
    }

    @Test
    void publishedStatusReachesListenerOfThatBatch() throws Exception {
        Messages messages = connectAndRegister(BATCH);
        BatchCalculationDto status = status(BATCH, 7);

        publisher.publish(BATCH, status);

        assertEquals(MAPPER.writeValueAsString(status), messages.next());
    }

    @Test
    void listenerOfAnotherBatchReceivesNothing() throws Exception {
        Messages other = connectAndRegister(OTHER_BATCH);
        Messages listener = connectAndRegister(BATCH);

        publisher.publish(BATCH, status(BATCH, 7));

        assertNotNull(listener.next());
        assertNull(other.poll(500), "a listener of another batch got the status");
    }

    @Test
    void lateListenerGetsTheLastStatus() throws Exception {
        publisher.publish(LATE_BATCH, status(LATE_BATCH, 7));
        BatchCalculationDto last = status(LATE_BATCH, 8);
        publisher.publish(LATE_BATCH, last);

        Messages late = connect(LATE_BATCH);

        assertEquals(MAPPER.writeValueAsString(last), late.next());
        assertNull(late.poll(500), "more than the last status was sent");
    }

    /**
     * A batch queued through the application runs on the batch pool after its row is committed. Its one scenario has no
     * areas, so there is nothing to calculate and the batch ends with that scenario failed.
     */
    @Test
    void queuedBatchEndsWithItsScenarioFailed() throws Exception {
        int[] baselineAndScenario = QuarkusTransaction.requiringNew().call(() -> {
            var rows = new DbRows(em);
            int baseline = rows.baseline("Batch baseline");
            return new int[]{baseline, rows.scenario(baseline)};
        });
        int baseline = baselineAndScenario[0];
        int scenario = baselineAndScenario[1];
        Integer batch = null;
        try {
            batch = calcService.queueBatchCalculation(new int[]{scenario}, DbRows.OWNER, null).getId();
            Messages messages = connect(batch);

            JsonNode last = MAPPER.readTree(messages.next());
            while (!last.get("currentEntity").isNull())
                last = MAPPER.readTree(messages.next());

            assertEquals(batch, last.get("id").asInt());
            assertEquals(List.of(scenario), ints(last.get("failed")));
            assertEquals(List.of(), ints(last.get("calculated")));
            assertTrue(ended(batch), "the batch is still running");
            assertEquals(1, log.records().size());
            // The scenario has no geometry. Any other cause is a failure that this test does not expect.
            assertInstanceOf(NullPointerException.class, log.causes().getFirst());
            int id = batch;
            assertEquals("{" + scenario + "}|{}", QuarkusTransaction.requiringNew().call(() -> new DbRows(em)
                .single("SELECT failed::text || '|' || calculated::text FROM batchcalculation "
                    + "WHERE batchcalc_id = :id", "id", id)));
        } finally {
            if (batch != null) {
                ended(batch);
                publisher.forget(batch);
            }
            Integer id = batch;
            QuarkusTransaction.requiringNew().run(() -> {
                if (id != null)
                    delete("DELETE FROM batchcalculation WHERE batchcalc_id = :id", id);
                delete("DELETE FROM scenario WHERE id = :id", scenario);
                delete("DELETE FROM baselineversion WHERE bver_id = :id", baseline);
            });
        }
    }

    /** Waits up to 30 s for the batch to end, and says whether it has. */
    private boolean ended(int batch) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (runner.isRunning(batch) && System.nanoTime() < deadline)
            Thread.sleep(50);
        return !runner.isRunning(batch);
    }

    private void delete(String sql, int id) {
        em.createNativeQuery(sql).setParameter("id", id).executeUpdate();
    }

    private static List<Integer> ints(JsonNode array) {
        var ints = new ArrayList<Integer>();
        array.forEach(n -> ints.add(n.asInt()));
        return ints;
    }

    private static BatchCalculationDto status(int batchId, int currentEntity) {
        var batch = new BatchCalculation();
        batch.setId(batchId);
        batch.setEntities(new int[]{7, 8});
        var status = new BatchCalculationDto(batch, null);
        status.setCurrentEntity(currentEntity);
        return status;
    }

    /**
     * Opens a socket to the batch and waits until the server has registered it, so that the next status is sent to it
     * live. An open socket is not enough, because the server accepts it before it registers it. The status published
     * here first proves it: the server sends the last status of the batch when it registers a connection.
     */
    private Messages connectAndRegister(int batchId) throws Exception {
        BatchCalculationDto first = status(batchId, 1);
        publisher.publish(batchId, first);
        Messages messages = connect(batchId);
        assertEquals(MAPPER.writeValueAsString(first), messages.next());
        return messages;
    }

    /** Opens a socket to the batch, without credentials. */
    private Messages connect(int batchId) throws Exception {
        URI uri = URI.create("ws://" + batchStatus.getHost() + ":" + batchStatus.getPort() + batchStatus.getPath()
            + batchId);
        var messages = new Messages();
        sockets.add(http.newWebSocketBuilder().buildAsync(uri, messages).get(10, TimeUnit.SECONDS));
        return messages;
    }

    /** The text messages a socket receives, in order. */
    private static class Messages implements WebSocket.Listener {
        private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
        private final StringBuilder partial = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                received.add(partial.toString());
                partial.setLength(0);
            }
            socket.request(1);
            return null;
        }

        String next() throws InterruptedException {
            String message = poll(30_000);
            assertNotNull(message, "no message within 30 s");
            return message;
        }

        String poll(long millis) throws InterruptedException {
            return received.poll(millis, TimeUnit.MILLISECONDS);
        }
    }
}
