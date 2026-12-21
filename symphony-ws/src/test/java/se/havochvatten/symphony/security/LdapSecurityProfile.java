package se.havochvatten.symphony.security;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.List;
import java.util.Map;

/**
 * The test profile with the default build's identity store: LDAP (an in-memory directory), form login only, no
 * embedded users and no bind account, so the directory is searched anonymously. The {@code %test.} keys are
 * overridden because they would win over unprofiled ones.
 */
public class LdapSecurityProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of(
            "%test.quarkus.security.ldap.enabled", "true",
            "%test.quarkus.security.users.embedded.enabled", "false",
            "%test.quarkus.http.auth.basic", "false",
            // What the default build's ${SYMPHONY_LDAP_BIND_DN:} and ${SYMPHONY_LDAP_BIND_PASSWORD:} give when unset
            "quarkus.security.ldap.dir-context.principal", "",
            "quarkus.security.ldap.dir-context.password", "");
    }

    @Override
    public List<TestResourceEntry> testResources() {
        return List.of(new TestResourceEntry(InMemoryLdapResource.class));
    }
}
