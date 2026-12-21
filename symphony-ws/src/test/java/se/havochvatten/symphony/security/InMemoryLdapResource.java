package se.havochvatten.symphony.security;

import com.unboundid.ldap.listener.InMemoryDirectoryServer;
import com.unboundid.ldap.listener.InMemoryDirectoryServerConfig;
import com.unboundid.ldap.listener.InMemoryListenerConfig;
import com.unboundid.ldap.sdk.LDAPException;
import com.unboundid.ldif.LDIFReader;
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.Map;

/**
 * UnboundID's in-memory directory server on a free port on 127.0.0.1, loaded with {@code ldap/directory.ldif}.
 * Anonymous search is allowed, as in the directory it stands in for.
 */
public class InMemoryLdapResource implements QuarkusTestResourceLifecycleManager {
    static final String BASE_DN = "o=Example";
    static final String USERS_DN = "ou=Users,o=Example";
    static final String GROUPS_DN = "ou=Groups,o=Example";

    private InMemoryDirectoryServer server;

    @Override
    public Map<String, String> start() {
        try {
            InetAddress loopback = InetAddress.getByName("127.0.0.1");
            int port;
            try (ServerSocket socket = new ServerSocket(0, 1, loopback)) {
                port = socket.getLocalPort();
            }
            InMemoryDirectoryServerConfig config = new InMemoryDirectoryServerConfig(BASE_DN);
            config.setSchema(null);
            config.setListenerConfigs(InMemoryListenerConfig.createLDAPConfig("ldap", loopback, port, null));
            server = new InMemoryDirectoryServer(config);
            try (InputStream ldif = getClass().getClassLoader().getResourceAsStream("ldap/directory.ldif")) {
                if (ldif == null)
                    throw new IllegalStateException("ldap/directory.ldif is not on the test class path");
                server.importFromLDIF(true, new LDIFReader(ldif));
            }
            server.startListening();
            return Map.of(
                "quarkus.security.ldap.dir-context.url", "ldap://127.0.0.1:" + port,
                "quarkus.security.ldap.identity-mapping.search-base-dn", USERS_DN,
                "quarkus.security.ldap.identity-mapping.attribute-mappings.\"roles\".filter-base-dn", GROUPS_DN);
        } catch (LDAPException e) {
            throw new IllegalStateException("could not start the in-memory directory", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Stops answering on the port, as a directory outage would; {@link #restart()} listens on it again. */
    @Override
    public void stop() {
        if (server != null)
            server.shutDown(true);
    }

    void restart() throws LDAPException {
        server.startListening();
    }

    @Override
    public void inject(TestInjector testInjector) {
        testInjector.injectIntoFields(this, new TestInjector.MatchesType(InMemoryLdapResource.class));
    }
}
