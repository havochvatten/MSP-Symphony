package se.havochvatten.symphony.security;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Locale;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Without Basic, as in the default build, a call without a valid session gets a plain 401. A {@code WWW-Authenticate:
 * Basic} header would make the browser pop up its own password dialog over the SPA.
 */
@QuarkusTest
@TestProfile(ProdLikeSecurityProfile.class)
class ProdLikeChallengeTest {

    @Test
    void anonymousXhrGets401WithoutBasicChallenge() {
        assertPlain401(getAreas(xhr()));
    }

    @Test
    void xhrWithAnInvalidSessionCookieGets401WithoutBasicChallenge() {
        assertPlain401(getAreas(xhr().cookie(LoginFlowTest.COOKIE, "garbage")));
    }

    @Test
    void xhrWithAnExpiredSessionCookieGets401WithoutBasicChallenge() {
        String valid = LoginFlowTest.sessionCookie(Duration.ofMinutes(1));
        String expired = LoginFlowTest.sessionCookie(Duration.ofMinutes(-1));

        assertEquals(200, getAreas(xhr().cookie(LoginFlowTest.COOKIE, valid)).statusCode(),
            "a cookie made the same way, but not expired, is a session");
        assertPlain401(getAreas(xhr().cookie(LoginFlowTest.COOKIE, expired)));
    }

    @Test
    void basicCredentialsAreNotAccepted() {
        int status = given().auth().preemptive().basic("testuser", "test-password")
            .when().get("/service/user/area/all")
            .statusCode();

        assertEquals(401, status);
    }

    private static RequestSpecification xhr() {
        return given().header("X-Requested-With", "XMLHttpRequest");
    }

    private static Response getAreas(RequestSpecification request) {
        return request.when().get("/service/user/area/all");
    }

    private static void assertPlain401(Response response) {
        assertEquals(401, response.statusCode());
        String challenge = response.header("WWW-Authenticate");
        // The scheme name is case-insensitive, and Quarkus writes it in lower case
        assertFalse(challenge != null && challenge.toLowerCase(Locale.ROOT).contains("basic"),
            "WWW-Authenticate: " + challenge);
    }
}
