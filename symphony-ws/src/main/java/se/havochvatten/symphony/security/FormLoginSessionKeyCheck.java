package se.havochvatten.symphony.security;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/**
 * Refuses to start the application when the form login has no usable key for its session cookie. Quarkus itself
 * starts anyway. Without a key it makes one up and writes it to the log, so every restart logs everyone out and
 * nodes behind the same address do not accept each other's sessions. With a key that is too short it fails every
 * request.
 * <p>
 * The local build falls back to a key that is public in the repository. That is allowed, but logged as a warning.
 */
@ApplicationScoped
public class FormLoginSessionKeyCheck {
    private static final Logger LOG = LoggerFactory.getLogger(FormLoginSessionKeyCheck.class);
    private static final String FORM_LOGIN_ENABLED = "quarkus.http.auth.form.enabled";
    private static final String SESSION_KEY = "quarkus.http.auth.session.encryption-key";
    private static final String PUBLIC_SESSION_KEY = "symphony.public-session-key";
    /** The shortest key Quarkus accepts. */
    private static final int MIN_LENGTH = 16;

    void checkAtStartup(@Observes StartupEvent event) {
        check(ConfigProvider.getConfig());
    }

    /**
     * Fails if the form login is enabled and the key is missing, blank or too short, and warns if it is the public
     * one. Never prints the key.
     */
    static void check(Config config) {
        if (!config.getOptionalValue(FORM_LOGIN_ENABLED, Boolean.class).orElse(false))
            return;
        Optional<String> key = config.getOptionalValue(SESSION_KEY, String.class);
        if (key.filter(k -> !k.isBlank() && k.length() >= MIN_LENGTH).isEmpty())
            throw new IllegalStateException("The key that encrypts the session cookie is missing, blank or shorter than "
                + MIN_LENGTH + " characters. Set the environment variable SYMPHONY_SESSION_KEY (" + SESSION_KEY
                + ") to a secret value, the same on every node and after every restart.");
        if (key.equals(config.getOptionalValue(PUBLIC_SESSION_KEY, String.class)))
            LOG.warn("The session cookie is encrypted with a key that is public in the Symphony repository. Anyone who can "
                + "reach this server can forge a login as any user. Set the environment variable SYMPHONY_SESSION_KEY to a "
                + "secret value, unless this is only for development.");
    }
}
