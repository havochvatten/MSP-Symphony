package se.havochvatten.symphony.appconfig;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.Startup;
import jakarta.inject.Inject;
import org.geotools.referencing.CRS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.calculation.JaiSetup;
import se.havochvatten.symphony.service.PropertiesService;

/** Runs the application's startup work in a fixed order and reports what it finds. Never throws. */
@ApplicationScoped
public class SymphonyStartup {
    private static final Logger LOG = LoggerFactory.getLogger(SymphonyStartup.class);

    @Inject
    PropertiesService props;

    void onStartup(@Observes Startup event) {
        try {
            JaiSetup.ensureRegistered();
            JaiSetup.configureTileCache(props.getPropertyAsInt("calc.jai.tilecache.capacity", 1024));
            var missing = JaiSetup.missingOperations();
            if (missing.isEmpty()) {
                LOG.info("JAI operations registered: {}", String.join(", ", JaiSetup.operationNames()));
            } else {
                LOG.error("JAI operations missing: {}", String.join(", ", missing));
            }
        } catch (RuntimeException e) {
            LOG.error("JAI setup failed", e);
        }

        try {
            CRS.decode("EPSG:3035");
        } catch (Exception e) {
            LOG.error("Could not decode EPSG:3035, the EPSG database is not usable", e);
        }
    }
}
