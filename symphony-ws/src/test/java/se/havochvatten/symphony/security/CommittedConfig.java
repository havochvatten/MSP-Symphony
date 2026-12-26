package se.havochvatten.symphony.security;

import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.configuration.QuarkusConfigBuilderCustomizer;
import io.smallrye.config.EnvConfigSource;
import io.smallrye.config.PropertiesConfigSource;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Map;

/**
 * The committed application.properties, resolved for one profile as Quarkus resolves it, without starting Quarkus. The
 * environment and the system properties of the machine are left out: only the given variables are set.
 */
final class CommittedConfig {
    private static final Path APPLICATION_PROPERTIES = Path.of("src/main/resources/application.properties");

    private CommittedConfig() {
    }

    static SmallRyeConfig resolve(String profile, Map<String, String> environment) {
        try {
            return new SmallRyeConfigBuilder()
                .withCustomizers(new QuarkusConfigBuilderCustomizer(LaunchMode.NORMAL))
                .addDefaultInterceptors()
                .withSources(
                    new PropertiesConfigSource(APPLICATION_PROPERTIES.toUri().toURL(), 250),
                    new EnvConfigSource(environment, 300),
                    new PropertiesConfigSource(Map.of("quarkus.profile", profile), "profile", 400))
                .build();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
