package se.havochvatten.symphony.security;

import org.eclipse.microprofile.config.Config;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How users log in to the default build: with the form and against the directory. No other test runs with its profile,
 * so a changed or profiled line in application.properties would go unnoticed.
 */
class DefaultBuildConfigTest {
    private static final String EMBEDDED_USERS = "quarkus.security.users.embedded.enabled";

    private final Config config = CommittedConfig.resolve("prod", Map.of());

    @Test
    void formLoginIsOnAndBasicIsOff() {
        assertTrue(isOn("quarkus.http.auth.form.enabled"));
        assertFalse(isOn("quarkus.http.auth.basic"));
    }

    @Test
    void usersComeFromTheDirectoryOnly() {
        assertTrue(isOn("quarkus.security.ldap.enabled"));
        assertFalse(isOn("quarkus.security.users.file.enabled"));
        assertFalse(isOn(EMBEDDED_USERS));
    }

    /** A session lasts 30 days without use, and its cookie is renewed at most once a day. */
    @Test
    void sessionCookieLasts30DaysAndIsRenewedOnceADay() {
        assertEquals("P30D", config.getValue("quarkus.http.auth.form.timeout", String.class));
        assertEquals("P1D", config.getValue("quarkus.http.auth.form.new-cookie-interval", String.class));
    }

    /** The local build has the opposite values, so the profile is really applied. */
    @Test
    void localBuildUsesTheUsersFileAndBasic() {
        Config local = CommittedConfig.resolve("local", Map.of());

        assertEquals("true", local.getValue("quarkus.http.auth.basic", String.class));
        assertEquals("true", local.getValue("quarkus.security.users.file.enabled", String.class));
        assertEquals("false", local.getValue("quarkus.security.ldap.enabled", String.class));
    }

    /** The only profile with embedded users, so the name that the default build is checked for is the right one. */
    @Test
    void testsUseEmbeddedUsers() {
        Config test = CommittedConfig.resolve("test", Map.of());

        assertEquals("true", test.getValue(EMBEDDED_USERS, String.class));
    }

    private boolean isOn(String property) {
        return config.getOptionalValue(property, Boolean.class).orElse(false);
    }
}
