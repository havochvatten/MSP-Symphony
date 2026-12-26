package se.havochvatten.symphony.quarkus;

import io.quarkus.scheduler.Scheduler;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import se.havochvatten.symphony.scheduled.ScheduledDbPurge;
import se.havochvatten.symphony.service.PropertiesService;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The nightly purge of old calculation images. */
@QuarkusTest
class ScheduledDbPurgeTest {
    private static final String MAX_AGE = "calc.dbpurge_calculation_max_age_days";

    @Inject
    Scheduler scheduler;

    @Inject
    ScheduledDbPurge purge;

    @Inject
    EntityManager em;

    @Test
    void purgeIsScheduledForTheComingLocalMidnight() {
        Instant midnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant();

        assertEquals(midnight, scheduler.getScheduledJob("db-purge").getNextFireTime());
    }

    @Test
    @TestTransaction
    void purgeClearsOnlyOldCalculationImages() {
        QuarkusMock.installMockForType(propertiesWith(MAX_AGE, "30"), PropertiesService.class);
        var rows = new DbRows(em);
        int baseline = rows.baseline("Purge baseline");
        int snapshot = rows.snapshot(baseline);
        int old = rows.calculationWithImage(baseline, snapshot, "Old calculation", 31);
        int recent = rows.calculationWithImage(baseline, snapshot, "Recent calculation", 29);

        purge.purgeDatabase();
        em.clear();

        assertTrue(hasNoImage(rows, old), "the image of the old calculation is kept");
        assertFalse(hasNoImage(rows, recent), "the image of the recent calculation is cleared");
    }

    private static boolean hasNoImage(DbRows rows, int calculation) {
        return (Boolean) rows.single("SELECT cares_geotiff IS NULL FROM calculationresult WHERE cares_id = :id",
            "id", calculation);
    }

    /** The application's properties, with one more. */
    private static PropertiesService propertiesWith(String name, String value) {
        var properties = new PropertiesService() {
            @Override
            public String getProperty(String key) {
                return name.equals(key) ? value : super.getProperty(key);
            }
        };
        properties.load();
        return properties;
    }
}
