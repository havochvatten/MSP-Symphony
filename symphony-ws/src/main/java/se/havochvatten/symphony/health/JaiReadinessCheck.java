package se.havochvatten.symphony.health;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;
import org.geotools.referencing.CRS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.calculation.JaiSetup;

/** Up when calculations can run: Symphony's JAI operations are registered and the EPSG database is usable. */
@Readiness
@ApplicationScoped
public class JaiReadinessCheck implements HealthCheck {
    private static final Logger LOG = LoggerFactory.getLogger(JaiReadinessCheck.class);
    private static final String NAME = "jai";

    private final FailureLog failures = new FailureLog(LOG);

    @Override
    public HealthCheckResponse call() {
        try {
            var missing = String.join(", ", JaiSetup.missingOperations());
            if (!missing.isEmpty()) {
                LOG.warn("JAI operations missing: {}", missing);
                return HealthCheckResponse.named(NAME).down().withData("missing-operations", missing).build();
            }
            CRS.decode("EPSG:3035");
            failures.succeeded();
            return HealthCheckResponse.up(NAME);
        } catch (Throwable e) {
            // Nothing may escape: the message would end up in the response, and it can name files on the server.
            failures.failed("JAI or the EPSG database is not ready", e);
            return HealthCheckResponse.down(NAME);
        }
    }
}
