package se.havochvatten.symphony.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/**
 * Holds uploaded GeoPackage files between the inspect and the confirm step of a user-defined area import.
 * <p>
 * Entries belong to the user who uploaded them and expire after a fixed time. They are kept in the
 * application rather than in the HTTP session, so the resources stay free of the servlet API.
 */
@ApplicationScoped
public class GeoPackageImportStore {
    private static final Logger LOG = LoggerFactory.getLogger(GeoPackageImportStore.class);

    private record Entry(Path file, Instant expires) {}
    private record EntryKey(String owner, String key) {}

    private final Clock clock;
    private final Duration ttl;
    private final Map<EntryKey, Entry> entries = new HashMap<>();

    public GeoPackageImportStore() {
        this(Clock.systemUTC(), Duration.ofHours(1));
    }

    GeoPackageImportStore(Clock clock, Duration ttl) {
        this.clock = clock;
        this.ttl = ttl;
    }

    public synchronized void put(String owner, String key, Path file) {
        evictExpired();
        entries.put(new EntryKey(owner, key), new Entry(file, clock.instant().plus(ttl)));
    }

    /** Removes and returns the file stored for this owner and key, if it is still there. */
    public synchronized Optional<Path> take(String owner, String key) {
        evictExpired();
        return Optional.ofNullable(entries.remove(new EntryKey(owner, key))).map(Entry::file);
    }

    private void evictExpired() {
        Instant now = clock.instant();
        for (Iterator<Entry> it = entries.values().iterator(); it.hasNext(); ) {
            Entry entry = it.next();
            if (!entry.expires().isAfter(now)) {
                it.remove();
                try {
                    Files.deleteIfExists(entry.file());
                } catch (IOException e) {
                    LOG.warn("Could not delete expired GeoPackage upload {}", entry.file(), e);
                }
            }
        }
    }
}
