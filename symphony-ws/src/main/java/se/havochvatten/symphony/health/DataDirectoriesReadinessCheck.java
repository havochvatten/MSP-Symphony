package se.havochvatten.symphony.health;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.HealthCheckResponseBuilder;
import org.eclipse.microprofile.health.Readiness;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.service.PropertiesService;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.function.Predicate;

/**
 * Up when the summary models can be read and layer images can be cached. When it is down, the response names the
 * setting that is wrong; its value is only logged.
 * <p>
 * The summary models are loaded once, at startup. If their directory appears later, this check turns up, but the
 * application has no models until it is restarted.
 */
@Readiness
@ApplicationScoped
public class DataDirectoriesReadinessCheck implements HealthCheck {
    private static final Logger LOG = LoggerFactory.getLogger(DataDirectoriesReadinessCheck.class);

    @Inject
    PropertiesService props;

    private final FailureLog summaryModelsFailures = new FailureLog(LOG);
    private final FailureLog cacheFailures = new FailureLog(LOG);

    @Override
    public HealthCheckResponse call() {
        var response = HealthCheckResponse.named("data-directories").up();
        check(response, "data.summary_models_dir", "not a readable directory",
            DataDirectoriesReadinessCheck::isReadableDirectory, summaryModelsFailures);
        check(response, "data.cache_dir", "not a writable directory",
            DataDirectoriesReadinessCheck::isWritableOrCreatableDirectory, cacheFailures);
        return response.build();
    }

    private void check(HealthCheckResponseBuilder response, String setting, String problem, Predicate<Path> usable,
                       FailureLog failures) {
        try {
            String value = props.getProperty(setting);
            if (value != null && !value.isBlank() && usable.test(Path.of(value))) {
                failures.succeeded();
                return;
            }
            LOG.warn("{} is {}: {}", setting, problem, value);
        } catch (Throwable e) {
            // Nothing may escape: the message would end up in the response, and it can hold the path.
            failures.failed(setting + " could not be checked", e);
        }
        response.down().withData(setting, problem);
    }

    /** The execute permission is what allows opening the files in a directory. */
    private static boolean isReadableDirectory(Path dir) {
        return Files.isDirectory(dir) && Files.isReadable(dir) && Files.isExecutable(dir);
    }

    /**
     * The application creates the cache directory, with its parents, at the first layer image. Until then the nearest
     * ancestor that exists decides. A dangling link exists here, because no directory can be created in its place.
     */
    private static boolean isWritableOrCreatableDirectory(Path dir) {
        Path existing = dir.toAbsolutePath();
        while (existing != null && Files.notExists(existing, LinkOption.NOFOLLOW_LINKS)) {
            existing = existing.getParent();
        }
        return existing != null && Files.isDirectory(existing) && Files.isWritable(existing)
            && Files.isExecutable(existing);
    }
}
