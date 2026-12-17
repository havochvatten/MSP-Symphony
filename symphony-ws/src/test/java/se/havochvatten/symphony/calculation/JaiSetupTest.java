package se.havochvatten.symphony.calculation;

import org.junit.Test;
import se.havochvatten.symphony.calculation.jai.CIA.CumulativeImpactDescriptor;
import se.havochvatten.symphony.calculation.jai.CIA.RarityAdjustedCumulativeImpactDescriptor;
import se.havochvatten.symphony.calculation.jai.rescale2.Rescale2Descriptor;

import javax.media.jai.JAI;
import javax.media.jai.OperationDescriptor;
import javax.media.jai.OperationRegistry;
import javax.media.jai.registry.RenderedRegistryMode;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class JaiSetupTest {
    private static void unregisterSymphonyOperations() {
        OperationRegistry registry = JAI.getDefaultInstance().getOperationRegistry();
        for (OperationDescriptor descriptor : List.of(new Rescale2Descriptor(), new CumulativeImpactDescriptor(),
            new RarityAdjustedCumulativeImpactDescriptor())) {
            var existing = (OperationDescriptor) registry.getDescriptor(RenderedRegistryMode.MODE_NAME,
                descriptor.getName());
            if (existing != null) {
                // Dropping the descriptor drops its factories too. Unregistering the factories first and then
                // the descriptor fails after a replacement.
                registry.unregisterDescriptor(existing);
            }
        }
    }

    @Test
    public void registerOperationsRestoresRemovedOperations() {
        JaiSetup.ensureRegistered();
        unregisterSymphonyOperations();
        assertEquals(3, JaiSetup.missingOperations().size());
        JaiSetup.registerOperations();
        assertEquals(List.of(), JaiSetup.missingOperations());
    }

    @Test
    public void registerOperationsIsIdempotent() {
        JaiSetup.registerOperations();
        JaiSetup.registerOperations();
        assertEquals(List.of(), JaiSetup.missingOperations());
    }
}
