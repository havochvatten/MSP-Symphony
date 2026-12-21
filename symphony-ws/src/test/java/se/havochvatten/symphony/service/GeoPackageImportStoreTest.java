package se.havochvatten.symphony.service;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GeoPackageImportStoreTest {
    /** A clock that only moves when the test says so. */
    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private MutableClock clock;
    private GeoPackageImportStore store;
    private Path file;

    @Before
    public void setUp() throws IOException {
        clock = new MutableClock();
        store = new GeoPackageImportStore(clock, Duration.ofHours(1));
        file = tmp.newFile("upload.gpkg").toPath();
    }

    @Test public void takeReturnsFileForSameOwnerAndKey() {
        store.put("anna", "k1", file);
        assertEquals(Optional.of(file), store.take("anna", "k1"));
    }

    @Test public void takeIsEmptyForAnotherOwner() {
        store.put("anna", "k1", file);
        assertTrue(store.take("bert", "k1").isEmpty());
    }

    @Test public void takeRemovesTheEntry() {
        store.put("anna", "k1", file);
        store.take("anna", "k1");
        assertTrue(store.take("anna", "k1").isEmpty());
    }

    @Test public void expiredEntryIsEvictedAndFileDeleted() {
        store.put("anna", "k1", file);
        clock.advance(Duration.ofMinutes(61));
        assertTrue(store.take("anna", "k1").isEmpty());
        assertFalse(Files.exists(file));
    }
}
