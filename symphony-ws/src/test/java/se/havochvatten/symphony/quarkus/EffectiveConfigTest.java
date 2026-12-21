package se.havochvatten.symphony.quarkus;

import io.quarkus.runtime.configuration.MemorySize;
import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The values the running application ends up with, after every source and profile has been applied. Long
 * calibrations and regenerated reports rely on the 300 s limits, as they did on WildFly.
 */
@QuarkusTest
class EffectiveConfigTest {

    @Test
    void transactionTimeoutIs300s() {
        assertEquals(Duration.ofSeconds(300), ConfigProvider.getConfig()
            .getValue("quarkus.transaction-manager.default-transaction-timeout", Duration.class));
    }

    @Test
    void maxWorkerExecuteTimeIs300s() {
        assertEquals(Duration.ofSeconds(300), ConfigProvider.getConfig()
            .getValue("quarkus.vertx.max-worker-execute-time", Duration.class));
    }

    @Test
    void bodyLimitIs10M() {
        assertEquals(10L * 1024 * 1024, ConfigProvider.getConfig()
            .getValue("quarkus.http.limits.max-body-size", MemorySize.class).asLongValue());
    }
}
