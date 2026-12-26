package se.havochvatten.symphony.security;

import io.quarkus.runtime.StartupEvent;
import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusPrincipal;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Gives every authenticated identity Symphony's owner name as its principal name. Scenarios, calculations, areas and
 * settings are stored under that name, so the same person must get the same name however the login was typed: with
 * upper case letters, or with spaces around the name, which a directory can ignore when it looks up the user.
 * <p>
 * Augmentors run inside every authentication: the form login, the session cookie on each later request, Basic in
 * the local build, and any later mechanism such as OIDC. {@code @TestSecurity} identities skip augmentors unless
 * the annotation lists this class.
 */
@ApplicationScoped
public class OwnerNameAugmentor implements SecurityIdentityAugmentor {
    private static final String USERS_FILE_ENABLED = "quarkus.security.users.file.enabled";
    private static final String USERS_FILE = "quarkus.security.users.file.users";
    private static final String USERS_FILE_DEFAULT = "users.properties";

    /**
     * The one place that turns a login name into Symphony's owner name: the name in lower case, without spaces
     * around it. An OIDC login extends this, for example to take a {@code upn} claim and drop its {@code @domain}.
     */
    public static String canonical(String loginName) {
        return loginName.strip().toLowerCase(Locale.ROOT);
    }

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        if (identity.isAnonymous())
            return Uni.createFrom().item(identity);
        return Uni.createFrom().item(QuarkusSecurityIdentity.builder(identity)
            .setPrincipal(new QuarkusPrincipal(canonical(identity.getPrincipal().getName())))
            .build());
    }

    /**
     * A users file may only hold owner names. A user typed in another case could log in, but would then be looked
     * up under the lower-case name on the next request and lose the session.
     */
    void checkUsersFileAtStartup(@Observes StartupEvent event) {
        checkUsersFile(ConfigProvider.getConfig());
    }

    static void checkUsersFile(Config config) {
        if (config.getOptionalValue(USERS_FILE_ENABLED, Boolean.class).orElse(false))
            checkUsersFile(config.getOptionalValue(USERS_FILE, String.class).orElse(USERS_FILE_DEFAULT));
    }

    /**
     * Fails if a user name in the users file at {@code location} is not in canonical form, naming the line but
     * never the password. The location resolves as the properties-file realm resolves it: a file if one exists at
     * that path, otherwise a class path resource. A location that resolves to nothing is left to the realm.
     */
    static void checkUsersFile(String location) {
        try {
            Path path = Paths.get(location);
            URL url = Files.exists(path) ? path.toUri().toURL()
                : Thread.currentThread().getContextClassLoader().getResource(location);
            if (url == null)
                return;
            List<Integer> lines;
            try (InputStream in = url.openStream()) {
                lines = nonCanonicalNameLines(in);
            }
            if (!lines.isEmpty())
                throw new IllegalStateException("Users file " + location + ": the user "
                    + (lines.size() == 1 ? "name on line " : "names on lines ")
                    + lines.stream().map(String::valueOf).collect(Collectors.joining(", "))
                    + (lines.size() == 1 ? " is" : " are")
                    + " not in lower case. Symphony stores its owner names in lower case: rename the user.");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read users file " + location, e);
        }
    }

    /** The numbers of the lines whose user name is not canonical, read as the properties-file realm reads them. */
    private static List<Integer> nonCanonicalNameLines(InputStream users) throws IOException {
        List<Integer> lines = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(users, StandardCharsets.UTF_8));
        String line;
        int number = 0;
        while ((line = reader.readLine()) != null) {
            number++;
            String name = userName(line.trim());
            if (name != null && !canonical(name).equals(name))
                lines.add(number);
        }
        return lines;
    }

    /** The user name before the first unescaped = or :, or null for a comment or a line without one. */
    private static String userName(String line) {
        if (line.startsWith("#") || line.startsWith("!"))
            return null;
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\' && i + 1 < line.length()) {
                char next = line.charAt(++i);
                if (next == 'u' && i + 4 < line.length()) {
                    name.append((char) Integer.parseInt(line.substring(i + 1, i + 5), 16));
                    i += 4;
                } else {
                    name.append(next);
                }
            } else if (c == '=' || c == ':') {
                return name.toString().trim();
            } else {
                name.append(c);
            }
        }
        return null;
    }
}
