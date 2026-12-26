package se.havochvatten.symphony.security;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.vertx.http.runtime.security.PersistentLoginManager;
import io.restassured.RestAssured;
import io.restassured.config.EncoderConfig;
import io.restassured.response.Response;
import io.vertx.core.http.Cookie;
import io.vertx.ext.web.RoutingContext;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * The SPA logs in by posting a form to {@code /symphony-ws/service/login}, the server answers with an encrypted
 * session cookie, and {@code /getuser} with that cookie tells the SPA who is logged in. The users are the embedded
 * test users.
 */
@QuarkusTest
class LoginFlowTest {
    static final String COOKIE = "quarkus-credential";
    static final String FORM = "application/x-www-form-urlencoded";

    @Test
    void formLoginThenGetUser() {
        Response login = login("testuser", "test-password");

        assertEquals(200, login.statusCode());
        String cookie = login.cookie(COOKIE);
        assertNotNull(cookie, "the login sets " + COOKIE);

        given().cookie(COOKIE, cookie)
            .when().get("/service/getuser")
            .then().statusCode(200).body("username", is("testuser"));
    }

    @Test
    void wrongPasswordIs401() {
        Response login = login("testuser", "wrong-password");

        assertEquals(401, login.statusCode());
        assertEquals(null, login.cookie(COOKIE));
    }

    /**
     * The body is exactly what the SPA's HttpParams sends: encodeURIComponent, except that it leaves ; and = (among
     * others) unescaped. The password is {@code p+ & % å;=x}.
     */
    @Test
    void passwordWithSpecialCharactersWorks() {
        Response login = given()
            .config(RestAssured.config().encoderConfig(
                EncoderConfig.encoderConfig().appendDefaultContentCharsetToContentTypeIfUndefined(false)))
            .contentType(FORM)
            .body("username=specialuser&password=p%2B%20%26%20%25%20%C3%A5;=x")
            .when().post("/service/login");

        assertEquals(200, login.statusCode());
        given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser")
            .then().statusCode(200).body("username", is("specialuser"));
    }

    @Test
    void userWithoutSymphonyRoleGets401OnGetUser() {
        Response login = login("testnorole", "test-password");
        assertEquals(200, login.statusCode());

        Response getUser = given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser");

        assertEquals(401, getUser.statusCode());
        assertTrue(clearsFormCookie(getUser), "Set-Cookie: " + getUser.headers().getValues("Set-Cookie"));
    }

    @Test
    void anonymousGetUserIs401() {
        assertEquals(401, given().when().get("/service/getuser").statusCode());
    }

    @Test
    void anonymousLogoutIs200() {
        assertEquals(200, given().when().post("/service/logout").statusCode());
    }

    @Test
    void logoutExpiresTheCookie() {
        Response login = login("testuser", "test-password");
        assertEquals(200, login.statusCode());

        Response logout = given().cookie(COOKIE, login.cookie(COOKIE))
            .when().post("/service/logout");

        assertEquals(200, logout.statusCode());
        assertTrue(clearsFormCookie(logout), "Set-Cookie: " + logout.headers().getValues("Set-Cookie"));
    }

    /**
     * A new cookie in the answer to a request that is still running at logout would log the browser in again. So only
     * the first requests after a day get one, not every request after a minute.
     */
    @Test
    void sessionCookieIsRenewedOnceADay() {
        Duration timeout = ConfigProvider.getConfig().getValue("quarkus.http.auth.form.timeout", Duration.class);
        String halfADayOld = sessionCookie(timeout.minusHours(12));
        String overADayOld = sessionCookie(timeout.minusHours(25));

        assertEquals(null, getUser(halfADayOld).cookie(COOKIE), "a cookie younger than a day is kept");
        String renewed = getUser(overADayOld).cookie(COOKIE);
        assertNotNull(renewed, "a session in use does not end, so an old cookie is replaced");
        assertEquals(null, getUser(renewed).cookie(COOKIE), "the new cookie starts a new day");
    }

    @Test
    void logoutWithBasicIs200() {
        Response logout = given().auth().preemptive().basic("testuser", "test-password")
            .when().post("/service/logout");

        assertEquals(200, logout.statusCode());
        assertFalse(clearsFormCookie(logout));
    }

    @Test
    void mixedCaseUserInUsersFileIsRejectedAtStartup(@TempDir Path dir) throws IOException {
        Path bad = dir.resolve("bad-users.properties");
        Files.writeString(bad, "# users\ntestuser=first-secret\nAnna=second-secret\n");
        Path good = dir.resolve("good-users.properties");
        Files.writeString(good, "# users\ntestuser=first-secret\nanna=second-secret\n");

        IllegalStateException e = assertThrows(IllegalStateException.class,
            () -> OwnerNameAugmentor.checkUsersFile(bad.toString()));

        assertTrue(e.getMessage().contains("line 3"), e.getMessage());
        assertFalse(e.getMessage().contains("second-secret"), e.getMessage());
        assertDoesNotThrow(() -> OwnerNameAugmentor.checkUsersFile(good.toString()));
    }

    /** A users file is a properties file, where a letter can be written as an escape. */
    @Test
    void everyMixedCaseUserIsNamedAlsoAnEscapedOne(@TempDir Path dir) throws IOException {
        Path bad = dir.resolve("bad-users.properties");
        Files.writeString(bad, "\\u0041nna=x\n\\u0061nna=x\nBo=x\n");

        String message = assertThrows(IllegalStateException.class,
            () -> OwnerNameAugmentor.checkUsersFile(bad.toString())).getMessage();

        assertTrue(message.contains("the user names on lines 1, 3 are not in lower case"), message);
    }

    /** On the committed configuration, so it fails if the check and the configuration mean different properties. */
    @Test
    void onlyTheBuildWithAUsersFileChecksIt(@TempDir Path dir) throws IOException {
        Path bad = Files.writeString(dir.resolve("bad-users.properties"), "Anna=x\n");
        var local = CommittedConfig.resolve("local", Map.of("SYMPHONY_USERS_FILE", bad.toString()));
        var prod = CommittedConfig.resolve("prod", Map.of("QUARKUS_SECURITY_USERS_FILE_USERS", bad.toString()));

        assertThrows(IllegalStateException.class, () -> OwnerNameAugmentor.checkUsersFile(local));
        assertDoesNotThrow(() -> OwnerNameAugmentor.checkUsersFile(prod));
    }

    static Response login(String username, String password) {
        return given()
            .contentType(FORM)
            .formParam("username", username)
            .formParam("password", password)
            .when().post("/service/login");
    }

    private static Response getUser(String cookie) {
        Response response = given().cookie(COOKIE, cookie).when().get("/service/getuser");
        assertEquals(200, response.statusCode());
        return response;
    }

    /** A session cookie for testuser as Quarkus itself makes it, that expires after {@code validFor} from now. */
    static String sessionCookie(Duration validFor) {
        String key = ConfigProvider.getConfig().getValue("quarkus.http.auth.session.encryption-key", String.class);
        var manager = new PersistentLoginManager(key, COOKIE, validFor.toMillis(), 0, true, "STRICT", "/",
            -1, null);
        RoutingContext context = mock(RoutingContext.class);
        manager.save("testuser", context, COOKIE, null, false);
        ArgumentCaptor<Cookie> cookie = ArgumentCaptor.forClass(Cookie.class);
        verify(context).addCookie(cookie.capture());
        return cookie.getValue().getValue();
    }

    /** Whether the response sets the form cookie to expire now (Max-Age=0 or an Expires in the past). */
    static boolean clearsFormCookie(Response response) {
        List<String> setCookies = response.headers().getValues("Set-Cookie");
        for (String setCookie : setCookies) {
            if (!setCookie.startsWith(COOKIE + "="))
                continue;
            for (String attribute : setCookie.split(";")) {
                String a = attribute.trim();
                if (a.equalsIgnoreCase("Max-Age=0"))
                    return true;
                if (a.regionMatches(true, 0, "Expires=", 0, 8)) {
                    ZonedDateTime expires = ZonedDateTime.parse(a.substring(8), DateTimeFormatter.RFC_1123_DATE_TIME);
                    if (expires.isBefore(ZonedDateTime.now()))
                        return true;
                }
            }
        }
        return false;
    }
}
