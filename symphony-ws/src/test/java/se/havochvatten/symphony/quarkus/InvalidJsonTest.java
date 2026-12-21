package se.havochvatten.symphony.quarkus;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;

/** A request body that cannot be read is the client's error: 400, not 500. */
@QuarkusTest
class InvalidJsonTest {

    @Test
    void truncatedJsonIs400() {
        assertBadRequest("{\"name\": \"Truncated\", \"areas\": [");
    }

    @Test
    void unknownPropertyIs400() {
        assertBadRequest("{\"name\": \"Unknown property\", \"noSuchProperty\": true}");
    }

    private static void assertBadRequest(String body) {
        given()
            .auth().preemptive().basic("testuser", "test-password")
            .contentType("application/json")
            .body(body)
            .when().post("/service/scenario")
            .then().statusCode(400);
    }
}
