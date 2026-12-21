package se.havochvatten.symphony.security;

import io.quarkus.test.junit.QuarkusTestProfile;

import java.util.Map;

/**
 * The test profile with Basic authentication switched off, as in the default build: form login is the only
 * mechanism. The {@code %test.} key is overridden because it would win over an unprofiled one.
 */
public class ProdLikeSecurityProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("%test.quarkus.http.auth.basic", "false");
    }
}
