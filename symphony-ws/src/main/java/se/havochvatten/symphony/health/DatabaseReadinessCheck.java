package se.havochvatten.symphony.health;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.SQLException;

/** Up when the database answers a query. */
@Readiness
@ApplicationScoped
public class DatabaseReadinessCheck implements HealthCheck {
    private static final Logger LOG = LoggerFactory.getLogger(DatabaseReadinessCheck.class);
    private static final String NAME = "database";
    private static final int ANSWER_TIMEOUT_MS = 5_000;

    @Inject
    DataSource dataSource;

    private final FailureLog failures = new FailureLog(LOG);

    @Override
    public HealthCheckResponse call() {
        try {
            query();
            // Only now, because closing the connection can fail as well
            failures.succeeded();
            return HealthCheckResponse.up(NAME);
        } catch (Throwable e) {
            // Nothing may escape: the message would end up in the response, and it can name the database host.
            failures.failed("The database is not ready", e);
            return HealthCheckResponse.down(NAME);
        }
    }

    private void query() throws SQLException {
        try (var connection = dataSource.getConnection()) {
            // Without a limit, a pooled connection to a host that has gone silent blocks the query. The pool restores
            // its own network timeout when the connection is closed.
            connection.setNetworkTimeout(Runnable::run, ANSWER_TIMEOUT_MS);
            try (var statement = connection.createStatement()) {
                statement.execute("select 1");
            }
        }
    }
}
