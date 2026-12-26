package se.havochvatten.symphony.health;

import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import se.havochvatten.symphony.service.PropertiesService;
import se.havochvatten.symphony.util.CapturedLog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Unusable directories are regular files or missing ones, not permission bits, which do not stop root. */
class DataDirectoriesReadinessCheckTest {
    private static final String SUMMARY_MODELS = "data.summary_models_dir";
    private static final String CACHE = "data.cache_dir";

    @RegisterExtension
    final CapturedLog log = new CapturedLog(DataDirectoriesReadinessCheck.class);

    @TempDir
    Path dir;

    private final PropertiesService props = mock(PropertiesService.class);
    private final DataDirectoriesReadinessCheck check = new DataDirectoriesReadinessCheck();

    @BeforeEach
    void bothDirectoriesExist() throws IOException {
        configure(SUMMARY_MODELS, Files.createDirectory(dir.resolve("models")).toString());
        configure(CACHE, Files.createDirectory(dir.resolve("cache")).toString());
        check.props = props;
    }

    @Test
    void existingDirectoriesAreUp() {
        assertUp();
    }

    @Test
    void missingSummaryModelsDirectoryIsDown() {
        configure(SUMMARY_MODELS, dir.resolve("missing").toString());

        assertDownNaming(SUMMARY_MODELS);
    }

    @Test
    void summaryModelsPathThatIsAFileIsDown() throws IOException {
        configure(SUMMARY_MODELS, Files.createFile(dir.resolve("file")).toString());

        assertDownNaming(SUMMARY_MODELS);
    }

    /** The application creates the cache directory at the first layer image, so a new installation lacks it. */
    @Test
    void missingCacheThatCanBeCreatedIsUpAndIsNotCreated() {
        Path parent = dir.resolve("not-yet");
        configure(CACHE, parent.resolve("cache").toString());

        assertUp();
        assertFalse(Files.exists(parent));
    }

    @Test
    void cachePathThatIsAFileIsDown() throws IOException {
        configure(CACHE, Files.createFile(dir.resolve("file")).toString());

        assertDownNaming(CACHE);
    }

    @Test
    void missingCacheBelowAFileIsDown() throws IOException {
        configure(CACHE, Files.createFile(dir.resolve("file")).resolve("cache").toString());

        assertDownNaming(CACHE);
    }

    @Test
    void cacheThatIsADanglingLinkIsDown() throws IOException {
        configure(CACHE, Files.createSymbolicLink(dir.resolve("link"), dir.resolve("missing")).toString());

        assertDownNaming(CACHE);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "bad\0path"})
    void unusableSettingIsDown(String value) {
        configure(SUMMARY_MODELS, value);
        configure(CACHE, value);

        assertDownNaming(SUMMARY_MODELS, CACHE);
    }

    /** One setting that works, or already has its stack trace in the log, does not affect the other. */
    @Test
    void stackTraceIsLoggedOncePerSettingUntilItIsUsable() {
        var models = new IllegalStateException("models");
        var cache = new IllegalStateException("cache");
        String usable = dir.toString();

        doThrow(models).when(props).getProperty(SUMMARY_MODELS);
        assertDown(SUMMARY_MODELS);
        doThrow(cache).when(props).getProperty(CACHE);
        assertDown(SUMMARY_MODELS, CACHE);
        doReturn(usable).when(props).getProperty(SUMMARY_MODELS);
        assertDown(CACHE);
        doThrow(models).when(props).getProperty(SUMMARY_MODELS);
        assertDown(SUMMARY_MODELS, CACHE);

        assertEquals(Arrays.asList(models, null, cache, null, models, null), log.causes());
    }

    private void configure(String setting, String value) {
        when(props.getProperty(setting)).thenReturn(value);
    }

    private void assertUp() {
        HealthCheckResponse response = check.call();

        assertEquals("data-directories", response.getName());
        assertEquals(Status.UP, response.getStatus());
        assertEquals(Optional.empty(), response.getData());
    }

    /** DOWN as in {@link #assertDown}, and a warning for each setting. */
    private void assertDownNaming(String... settings) {
        assertDown(settings);
        assertEquals(settings.length, log.records().size());
        log.records().forEach(entry -> assertEquals("WARN", entry.getLevel().getName()));
    }

    /** DOWN, with exactly the given settings as the keys of the data and no path in the values. */
    private void assertDown(String... settings) {
        HealthCheckResponse response = check.call();

        assertEquals("data-directories", response.getName());
        assertEquals(Status.DOWN, response.getStatus());
        var data = response.getData().orElseThrow();
        assertEquals(Set.of(settings), data.keySet());
        data.values().forEach(value -> assertFalse(value.toString().contains("/"), value.toString()));
    }
}
