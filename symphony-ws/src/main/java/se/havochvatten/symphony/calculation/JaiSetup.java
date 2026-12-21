package se.havochvatten.symphony.calculation;

import it.geosolutions.jaiext.JAIExt;
import se.havochvatten.symphony.calculation.jai.CIA.CumulativeImpactDescriptor;
import se.havochvatten.symphony.calculation.jai.CIA.RarityAdjustedCumulativeImpactDescriptor;
import se.havochvatten.symphony.calculation.jai.rescale2.Rescale2CRIF;
import se.havochvatten.symphony.calculation.jai.rescale2.Rescale2Descriptor;

import javax.media.jai.JAI;
import javax.media.jai.OperationDescriptor;
import javax.media.jai.OperationRegistry;
import javax.media.jai.registry.RIFRegistry;
import javax.media.jai.registry.RenderedRegistryMode;
import java.awt.image.renderable.RenderedImageFactory;
import java.util.List;
import java.util.stream.Stream;

/**
 * Initialises JAI-Ext and makes sure Symphony's own JAI operations are registered.
 * <p>
 * JAI-Ext reads META-INF/registryFile.jaiext through the class loader of the operation registry, which does not
 * always see the application (for instance in Quarkus dev and test mode). The operations are therefore also
 * registered programmatically.
 */
public final class JaiSetup {
    private static final String PRODUCT = "it.geosolutions.jaiext";

    private static boolean jaiExtInitialised;

    private JaiSetup() {
    }

    public static synchronized void ensureRegistered() {
        if (!jaiExtInitialised) {
            // According to JAI-Ext docs it is recommended to init from an application initializer
            JAIExt.initJAIEXT();
            jaiExtInitialised = true;
        }
        registerOperations();
    }

    /**
     * Registers each of Symphony's operations that is absent. An operation registered from another class loader
     * (the registry is JVM-wide and outlives a Quarkus dev-mode reload) is replaced by the current one.
     */
    static void registerOperations() {
        OperationRegistry registry = JAI.getDefaultInstance().getOperationRegistry();
        var cia = new CumulativeImpactDescriptor();
        var rarityAdjustedCia = new RarityAdjustedCumulativeImpactDescriptor();
        register(registry, new Rescale2Descriptor(), new Rescale2CRIF());
        register(registry, cia, cia);
        register(registry, rarityAdjustedCia, rarityAdjustedCia);
    }

    private static void register(OperationRegistry registry, OperationDescriptor descriptor,
                                 RenderedImageFactory factory) {
        String name = descriptor.getName();
        var existing = (OperationDescriptor) registry.getDescriptor(RenderedRegistryMode.MODE_NAME, name);
        if (existing != null && existing.getClass() == descriptor.getClass()) {
            return;
        }
        if (existing != null) {
            // Drops the descriptor's factories as well. Unregistering a factory first and then the descriptor
            // fails after a replacement.
            registry.unregisterDescriptor(existing);
        }
        registry.registerDescriptor(descriptor);
        RIFRegistry.register(registry, name, PRODUCT, factory);
    }

    /** Names of Symphony's own operations. */
    public static List<String> operationNames() {
        return Stream.of(new Rescale2Descriptor(), new CumulativeImpactDescriptor(),
                new RarityAdjustedCumulativeImpactDescriptor())
            .map(OperationDescriptor::getName)
            .toList();
    }

    /** Names of Symphony's operations that are not registered. */
    public static List<String> missingOperations() {
        OperationRegistry registry = JAI.getDefaultInstance().getOperationRegistry();
        return operationNames().stream()
            .filter(name -> registry.getDescriptor(RenderedRegistryMode.MODE_NAME, name) == null)
            .toList();
    }

    public static void configureTileCache(int megabytes) {
        JAI jai = JAI.getDefaultInstance();
        jai.getTileScheduler().setParallelism(Runtime.getRuntime().availableProcessors());
        jai.getTileCache().setMemoryCapacity(megabytes * 1024 * 1024L);
    }
}
