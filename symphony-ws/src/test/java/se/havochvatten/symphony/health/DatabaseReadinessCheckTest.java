package se.havochvatten.symphony.health;

import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.mockito.InOrder;
import se.havochvatten.symphony.util.CapturedLog;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.intThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatabaseReadinessCheckTest {
    @RegisterExtension
    final CapturedLog log = new CapturedLog(DatabaseReadinessCheck.class);

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final Statement statement = mock(Statement.class);
    private final DatabaseReadinessCheck check = new DatabaseReadinessCheck();

    @BeforeEach
    void setUp() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        check.dataSource = dataSource;
    }

    @Test
    void answeringDatabaseIsUpAndTheConnectionIsReturned() throws SQLException {
        HealthCheckResponse response = check.call();

        assertEquals("database", response.getName());
        assertEquals(Status.UP, response.getStatus());
        assertEquals(Optional.empty(), response.getData());
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void unreachableDatabaseIsDownWithoutDetails() throws SQLException {
        var cause = new SQLException("Connection to db.example.org:5432 refused");
        when(dataSource.getConnection()).thenThrow(cause);

        assertDownWithTheCauseOnlyLogged(cause);
    }

    @Test
    void failingQueryIsDownWithoutDetailsAndTheConnectionIsReturned() throws SQLException {
        var cause = new SQLException("An I/O error occurred while sending to db.example.org");
        when(statement.execute(anyString())).thenThrow(cause);

        assertDownWithTheCauseOnlyLogged(cause);

        verify(statement).close();
        verify(connection).close();
    }

    /** A monitoring system asks again every few seconds, for as long as the database is down. */
    @Test
    void stackTraceIsLoggedOnceUntilTheDatabaseHasBeenUp() throws SQLException {
        var refused = new SQLException("Connection to db.example.org:5432 refused");
        var password = new SQLException("password authentication failed");
        var refusedAgain = new SQLException("Connection to db.example.org:5432 refused");
        when(dataSource.getConnection())
            .thenThrow(refused, refused, password)
            .thenReturn(connection)
            .thenThrow(refusedAgain);

        for (int probe = 1; probe <= 3; probe++)
            assertDownWithoutDetails();
        assertEquals(Status.UP, check.call().getStatus());
        assertDownWithoutDetails();

        assertEquals(Arrays.asList(refused, null, null, refusedAgain), log.causes());
        String third = log.records().get(2).getMessage();
        assertTrue(third.contains("password authentication failed"), third);
    }

    @Test
    void connectionThatCannotBeClosedIsNoSuccess() throws SQLException {
        var cause = new SQLException("cannot reset the connection");
        doThrow(cause).when(connection).close();

        assertDownWithoutDetails();
        assertDownWithoutDetails();

        assertEquals(Arrays.asList(cause, null), log.causes());
    }

    /** A pooled connection to a host that has gone silent would otherwise block the query without a limit. */
    @Test
    void waitForTheAnswerIsLimitedBeforeTheQuery() throws SQLException {
        check.call();

        InOrder order = inOrder(connection, statement);
        order.verify(connection).setNetworkTimeout(any(), intThat(milliseconds -> milliseconds > 0));
        order.verify(statement).execute("select 1");
    }

    private void assertDownWithTheCauseOnlyLogged(Throwable cause) {
        assertDownWithoutDetails();
        log.assertOnlyWarning(cause);
    }

    private void assertDownWithoutDetails() {
        HealthCheckResponse response = check.call();

        assertEquals("database", response.getName());
        assertEquals(Status.DOWN, response.getStatus());
        assertEquals(Optional.empty(), response.getData());
    }
}
