package se.havochvatten.symphony.security;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.restassured.response.Response;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static se.havochvatten.symphony.security.LoginFlowTest.COOKIE;
import static se.havochvatten.symphony.security.LoginFlowTest.login;

/**
 * Form login against a directory shaped like the production one: users found by {@code cn} under the users OU,
 * roles from the groups that name the user as a direct member, searched without a bind account.
 */
@QuarkusTest
@TestProfile(LdapSecurityProfile.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class LdapLoginTest {

    InMemoryLdapResource directory;

    @Test
    @Order(1)
    void groupMemberLogsIn() {
        Response login = login("testuser", "test-password");

        assertEquals(200, login.statusCode());
        given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser")
            .then().statusCode(200).body("username", is("testuser"));
    }

    @Test
    @Order(2)
    void upperCaseLoginLandsOnLowerCaseOwner() {
        Response login = login("TESTUSER", "test-password");

        assertEquals(200, login.statusCode());
        given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser")
            .then().statusCode(200).body("username", is("testuser"));
    }

    /** The directory ignores spaces around the name, so such a login succeeds. */
    @Test
    @Order(3)
    void loginWithATrailingSpaceLandsOnThePlainOwner() {
        Response login = login("testuser ", "test-password");

        assertEquals(200, login.statusCode());
        given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser")
            .then().statusCode(200).body("username", is("testuser"));
    }

    @Test
    @Order(4)
    void nonMemberGets401() {
        Response login = login("noroleuser", "test-password");

        assertEquals(200, login.statusCode());
        given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser")
            .then().statusCode(401);
    }

    @Test
    @Order(5)
    void nestedOnlyMemberGets401() {
        Response login = login("nesteduser", "test-password");

        assertEquals(200, login.statusCode());
        given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser")
            .then().statusCode(401);
    }

    @Test
    @Order(6)
    void anonymousSearchWorksWithoutBindAccount() {
        var config = ConfigProvider.getConfig();
        assertTrue(config.getOptionalValue("quarkus.security.ldap.dir-context.principal", String.class).isEmpty());
        assertTrue(config.getOptionalValue("quarkus.security.ldap.dir-context.password", String.class).isEmpty());

        Response login = login("adminuser", "test-password");

        assertEquals(200, login.statusCode());
        given().cookie(COOKIE, login.cookie(COOKIE))
            .when().get("/service/getuser")
            .then().statusCode(200).body("username", is("adminuser"));
    }

    /** Runs last: it takes the directory down for a moment. */
    @Test
    @Order(7)
    void cachedIdentitySurvivesDirectoryOutage() throws Exception {
        assertNotNull(directory, "the test resource injects itself");
        Response login = login("testuser", "test-password");
        assertEquals(200, login.statusCode());

        directory.stop();
        try {
            given().cookie(COOKIE, login.cookie(COOKIE))
                .when().get("/service/getuser")
                .then().statusCode(200).body("username", is("testuser"));
        } finally {
            directory.restart();
        }
    }
}
