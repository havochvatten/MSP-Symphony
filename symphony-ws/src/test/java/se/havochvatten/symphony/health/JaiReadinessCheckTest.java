package se.havochvatten.symphony.health;

import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.HealthCheckResponse.Status;
import org.geotools.referencing.CRS;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.mockito.MockedStatic;
import org.opengis.referencing.FactoryException;
import se.havochvatten.symphony.calculation.JaiSetup;
import se.havochvatten.symphony.util.CapturedLog;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mockStatic;

/** JaiSetup is mocked, because the real JAI registry is shared by every test in the JVM. */
class JaiReadinessCheckTest {
    @RegisterExtension
    final CapturedLog log = new CapturedLog(JaiReadinessCheck.class);

    private final JaiReadinessCheck check = new JaiReadinessCheck();

    @Test
    void registeredOperationsAndUsableEpsgDatabaseAreUp() {
        try (MockedStatic<JaiSetup> jai = mockStatic(JaiSetup.class)) {
            jai.when(JaiSetup::missingOperations).thenReturn(List.of());

            HealthCheckResponse response = check.call();

            assertEquals("jai", response.getName());
            assertEquals(Status.UP, response.getStatus());
            assertEquals(Optional.empty(), response.getData());
        }
    }

    @Test
    void missingOperationsAreDownAndNamed() {
        try (MockedStatic<JaiSetup> jai = mockStatic(JaiSetup.class)) {
            jai.when(JaiSetup::missingOperations).thenReturn(List.of("Rescale2", "CumulativeImpact"));

            HealthCheckResponse response = check.call();

            assertEquals("jai", response.getName());
            assertEquals(Status.DOWN, response.getStatus());
            assertEquals(Optional.of(Map.of("missing-operations", "Rescale2, CumulativeImpact")), response.getData());
        }
    }

    @Test
    void unusableEpsgDatabaseIsDownWithoutDetails() {
        var cause = new FactoryException("cannot write /secret/path");
        try (MockedStatic<JaiSetup> jai = mockStatic(JaiSetup.class);
             MockedStatic<CRS> crs = mockStatic(CRS.class)) {
            jai.when(JaiSetup::missingOperations).thenReturn(List.of());
            crs.when(() -> CRS.decode("EPSG:3035")).thenThrow(cause);

            assertDownWithTheCauseOnlyLogged(cause);
        }
    }

    @Test
    void linkageErrorIsDownWithoutDetails() {
        var cause = new NoClassDefFoundError("javax/media/jai/JAI");
        try (MockedStatic<JaiSetup> jai = mockStatic(JaiSetup.class)) {
            jai.when(JaiSetup::missingOperations).thenThrow(cause);

            assertDownWithTheCauseOnlyLogged(cause);
        }
    }

    @Test
    void stackTraceIsLoggedOnceUntilTheCheckHasBeenUp() {
        var cause = new NoClassDefFoundError("javax/media/jai/JAI");
        try (MockedStatic<JaiSetup> jai = mockStatic(JaiSetup.class)) {
            jai.when(JaiSetup::missingOperations)
                .thenThrow(cause, cause)
                .thenReturn(List.of())
                .thenThrow(cause);

            assertDownWithoutDetails();
            assertDownWithoutDetails();
            assertEquals(Status.UP, check.call().getStatus());
            assertDownWithoutDetails();

            assertEquals(Arrays.asList(cause, null, cause), log.causes());
        }
    }

    private void assertDownWithTheCauseOnlyLogged(Throwable cause) {
        assertDownWithoutDetails();
        log.assertOnlyWarning(cause);
    }

    private void assertDownWithoutDetails() {
        HealthCheckResponse response = check.call();

        assertEquals("jai", response.getName());
        assertEquals(Status.DOWN, response.getStatus());
        assertEquals(Optional.empty(), response.getData());
    }
}
