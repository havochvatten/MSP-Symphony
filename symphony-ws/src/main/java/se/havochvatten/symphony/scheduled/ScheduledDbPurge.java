package se.havochvatten.symphony.scheduled;

import se.havochvatten.symphony.service.CalcService;
import se.havochvatten.symphony.service.PropertiesService;

import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Removes old calculation results every night. {@link se.havochvatten.symphony.appconfig.SymphonyStartup} also runs
 * it once at startup.
 */
@ApplicationScoped
public class ScheduledDbPurge {
    private static final Logger logger = Logger.getLogger(ScheduledDbPurge.class.getName());

    @Inject
    CalcService calcService;

    @Inject
    PropertiesService props;

    // runs every 24 hours (at 00:00)
    @Scheduled(identity = "db-purge", cron = "0 0 0 * * ?", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    public void purgeDatabase() {

        String maxDaysParam = props.getProperty("calc.dbpurge_calculation_max_age_days");

        if(maxDaysParam != null) {
            try {
                int maxDays = Integer.parseInt(maxDaysParam);
                Date earliest = new Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(maxDays));
                int removed = calcService.removeCalculationTiffOlderThan(earliest);
                logger.log(Level.INFO, () -> String.format("Removed %d calculation blobs older than (%d) days", removed, maxDays));
            } catch (NumberFormatException e) {
                logger.warning("Daily calculation blobs purge attempt failed: " +
                                    "Invalid integer value found for calc.dbpurge_calculation_max_age_days");
            }
        } else {
            logger.info("No database purging interval set, skipping");
        }
    }
}
