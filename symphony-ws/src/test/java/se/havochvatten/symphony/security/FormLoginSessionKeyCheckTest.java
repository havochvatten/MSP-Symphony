package se.havochvatten.symphony.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import se.havochvatten.symphony.util.CapturedLog;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the check on the committed application.properties, so it also fails if the check and the configuration do not
 * mean the same properties.
 */
class FormLoginSessionKeyCheckTest {
    private static final String KEY_OF_15 = "fake-key-15-lon";
    private static final String KEY_OF_16 = "fake-key-16-long";
    private static final String ENCRYPTION_KEY = "quarkus.http.auth.session.encryption-key";

    @RegisterExtension
    final CapturedLog log = new CapturedLog(FormLoginSessionKeyCheck.class);

    @Test
    void missingKeyIsRefused() {
        assertRefused("prod", Map.of());
    }

    @Test
    void blankKeyIsRefused() {
        assertRefused("prod", sessionKey(""));
        assertRefused("prod", sessionKey(" ".repeat(20)));
    }

    @Test
    void tooShortKeyIsRefusedWithoutPrintingIt() {
        String message = assertRefused("prod", sessionKey(KEY_OF_15));

        assertFalse(message.contains(KEY_OF_15), message);
    }

    @Test
    void longEnoughKeyIsAccepted() {
        assertAccepted("prod", sessionKey(KEY_OF_16));
    }

    @Test
    void keyIsNotNeededWithoutFormLogin() {
        assertAccepted("prod", Map.of("QUARKUS_HTTP_AUTH_FORM_ENABLED", "false"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "dev"})
    void usersFileBuildTakesTheKeyFromTheEnvironment(String profile) {
        assertEquals(KEY_OF_16, encryptionKey(profile, sessionKey(KEY_OF_16)));
        assertAccepted(profile, sessionKey(KEY_OF_16));

        assertEquals(List.of(), log.records());
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "dev"})
    void usersFileBuildWithoutAKeyStartsWithAWarning(String profile) {
        assertAccepted(profile, Map.of());

        assertWarnsAboutThePublicKey(encryptionKey(profile, Map.of()));
    }

    /** It must not fall back to the public key: whoever set the variable believes that it is in use. */
    @ParameterizedTest
    @ValueSource(strings = {"local", "dev"})
    void usersFileBuildRefusesAnUnusableKey(String profile) {
        assertRefused(profile, sessionKey(""));
        assertRefused(profile, sessionKey(" ".repeat(20)));
        assertRefused(profile, sessionKey(KEY_OF_15));

        assertEquals(List.of(), log.records());
    }

    @Test
    void thePublicKeyIsRecognisedHoweverItIsSet() {
        String publicKey = encryptionKey("local", Map.of());

        assertAccepted("prod", sessionKey(publicKey));

        assertWarnsAboutThePublicKey(publicKey);
    }

    @Test
    void aKeyInTheQuarkusPropertyIsNotThePublicKey() {
        assertAccepted("local", Map.of("QUARKUS_HTTP_AUTH_SESSION_ENCRYPTION_KEY", KEY_OF_16));

        assertEquals(List.of(), log.records());
    }

    @Test
    void testsRunWithTheirOwnKeyAndNoWarning() {
        assertAccepted("test", Map.of());

        assertEquals(List.of(), log.records());
    }

    private void assertWarnsAboutThePublicKey(String publicKey) {
        log.assertOnlyWarning(null);
        String message = log.records().getFirst().getMessage();
        assertTrue(message.contains("SYMPHONY_SESSION_KEY"), message);
        assertFalse(message.contains(publicKey), message);
    }

    private static String encryptionKey(String profile, Map<String, String> environment) {
        return CommittedConfig.resolve(profile, environment).getValue(ENCRYPTION_KEY, String.class);
    }

    private static Map<String, String> sessionKey(String key) {
        return Map.of("SYMPHONY_SESSION_KEY", key);
    }

    private static void assertAccepted(String profile, Map<String, String> environment) {
        assertDoesNotThrow(() -> FormLoginSessionKeyCheck.check(CommittedConfig.resolve(profile, environment)));
    }

    private static String assertRefused(String profile, Map<String, String> environment) {
        String message = assertThrows(IllegalStateException.class,
            () -> FormLoginSessionKeyCheck.check(CommittedConfig.resolve(profile, environment))).getMessage();
        assertTrue(message.contains("SYMPHONY_SESSION_KEY"), message);
        return message;
    }
}
