package se.havochvatten.symphony.appconfig;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.Startup;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import org.geotools.referencing.CRS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.calculation.JaiSetup;
import se.havochvatten.symphony.calculation.Operations;
import se.havochvatten.symphony.scheduled.ScheduledDbPurge;
import se.havochvatten.symphony.service.PropertiesService;
import se.havochvatten.symphony.service.SummaryModelConfigService;

/**
 * Runs the application's startup work in a fixed order and reports what it finds. Each step has its own try, so a
 * failure in one step never skips the next, and the observer never throws.
 */
@ApplicationScoped
public class SymphonyStartup {
    private static final Logger LOG = LoggerFactory.getLogger(SymphonyStartup.class);

    @Inject
    PropertiesService props;

    // An Instance, because Operations is a Singleton (no client proxy) and is created when it is injected. This keeps
    // a failure in its constructor inside its own step instead of failing the creation of this bean.
    @Inject
    Instance<Operations> operations;

    @Inject
    SummaryModelConfigService summaryModelConfigService;

    @Inject
    ScheduledDbPurge dbPurge;

    void onStartup(@Observes Startup event) {
        step("JAI registration", JaiSetup::ensureRegistered);
        step("JAI tile cache configuration",
            () -> JaiSetup.configureTileCache(props.getPropertyAsInt("calc.jai.tilecache.capacity", 1024)));
        step("JAI operations check", () -> {
            var missing = JaiSetup.missingOperations();
            if (missing.isEmpty()) {
                LOG.info("JAI operations registered: {}", String.join(", ", JaiSetup.operationNames()));
            } else {
                LOG.error("JAI operations missing: {}", String.join(", ", missing));
            }
        });
        step("EPSG:3035 decoding", () -> {
            try {
                CRS.decode("EPSG:3035");
            } catch (Exception e) {
                // Rethrown unchecked so that step() logs it with the message of the step.
                throw new IllegalStateException("the EPSG database is not usable", e);
            }
        });
        step("Operations creation", () -> operations.get().toString());
        // The models load in the bean's @PostConstruct, which runs when the call below reaches the bean.
        step("Summary model loading", () -> summaryModelConfigService.getAvailableBaselines());
        step("Database purge", () -> {
            LOG.info("ScheduledDbPurge run at startup");
            dbPurge.purgeDatabase();
        });
    }

    private static void step(String name, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException | LinkageError e) {
            LOG.error("Startup step failed: {}", name, e);
        }
    }
}
