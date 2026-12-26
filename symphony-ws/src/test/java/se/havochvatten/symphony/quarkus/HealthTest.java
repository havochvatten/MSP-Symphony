package se.havochvatten.symphony.quarkus;

import io.agroal.api.AgroalDataSource;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import se.havochvatten.symphony.health.DatabaseReadinessCheck;
import se.havochvatten.symphony.util.CapturedLog;

import java.net.URI;
import java.sql.SQLException;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What a monitoring system or an administrator sees of the running application, without logging in. */
@QuarkusTest
class HealthTest {

    /** The check logs the failure of the test below. */
    @RegisterExtension
    final CapturedLog log = new CapturedLog(DatabaseReadinessCheck.class);

    @Test
    void readinessIsUpWithThreeNamedChecks() {
        readiness().then()
            .statusCode(200)
            .body("status", is("UP"))
            .body("checks.name", containsInAnyOrder("database", "jai", "data-directories"))
            .body("checks.status", everyItem(is("UP")));
    }

    /** The database stays up for the other tests: in this one, the application gets a data source that fails. */
    @Test
    void readinessDoesNotExposeTheDatabaseUrl() throws SQLException {
        String url = ConfigProvider.getConfig().getValue("quarkus.datasource.jdbc.url", String.class);
        String host = URI.create(url.substring("jdbc:".length())).getHost();
        assertAnswersWithout(200, url, host);

        var cause = new SQLException("Connection to " + url + " refused");
        AgroalDataSource unreachable = mock(AgroalDataSource.class);
        when(unreachable.getConnection()).thenThrow(cause);
        QuarkusMock.installMockForType(unreachable, AgroalDataSource.class);

        assertAnswersWithout(503, url, host);
        log.assertOnlyWarning(cause);
    }

    private static void assertAnswersWithout(int status, String... secrets) {
        Response response = readiness();

        assertEquals(status, response.statusCode());
        for (String secret : secrets)
            assertFalse(response.asString().contains(secret), response.asString());
    }

    @Test
    void pingStillAnswersPong() {
        given().when().get("/service/ping")
            .then().statusCode(200).body(is("PONG"));
    }

    /** The health endpoints are outside the application's root path, /symphony-ws. */
    private static Response readiness() {
        return given().basePath("/").when().get("/q/health/ready");
    }
}
