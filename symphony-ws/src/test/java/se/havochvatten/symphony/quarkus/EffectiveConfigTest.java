package se.havochvatten.symphony.quarkus;

import io.quarkus.runtime.configuration.MemorySize;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.vertx.http.runtime.VertxHttpConfig;
import jakarta.inject.Inject;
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

    @Inject
    VertxHttpConfig http;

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

    /** Read from the settings object that the form login uses: a misspelt property leaves the default, 1 minute. */
    @Test
    void sessionCookieIsRenewedAfterOneDay() {
        assertEquals(Duration.ofDays(1), http.auth().form().newCookieInterval());
    }

    /** Without it, opening a connection to a database server that accepts it but never answers takes forever. */
    @Test
    void databaseDriverLoginTimeoutIs5s() {
        assertEquals("5", ConfigProvider.getConfig()
            .getValue("quarkus.datasource.jdbc.additional-jdbc-properties.loginTimeout", String.class));
    }
}
