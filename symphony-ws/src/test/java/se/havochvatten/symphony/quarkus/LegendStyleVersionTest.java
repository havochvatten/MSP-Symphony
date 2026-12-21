package se.havochvatten.symphony.quarkus;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import se.havochvatten.symphony.service.PropertiesService;
import se.havochvatten.symphony.util.StyleFingerprint;

import java.util.stream.Stream;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The SPA reads {@code version} from this body and puts it on every map image URL, so a changed style misses the
 * browser cache. The body must stay the same object with one string property.
 */
@QuarkusTest
class LegendStyleVersionTest {

    @Inject
    PropertiesService props;

    @Test
    void styleVersionBodyIsExactlyTheVersionObject() {
        String version = StyleFingerprint.combined(Stream.of("ecosystem", "pressure", "result", "comparison")
            .map(type -> props.getProperty("data.styles." + type))
            .toList());

        String body = given()
            .auth().preemptive().basic("testuser", "test-password")
            .when().get("/service/legend/style-version")
            .then().statusCode(200).contentType("application/json")
            .extract().asString();

        assertEquals("{\"version\":\"" + version + "\"}", body);
    }
}
