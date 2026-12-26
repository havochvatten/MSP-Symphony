package se.havochvatten.symphony.calculation;

import org.junit.Test;
import se.havochvatten.symphony.calculation.jai.CIA.CumulativeImpactDescriptor;
import se.havochvatten.symphony.calculation.jai.CIA.RarityAdjustedCumulativeImpactDescriptor;
import se.havochvatten.symphony.calculation.jai.rescale2.Rescale2Descriptor;

import javax.media.jai.JAI;
import javax.media.jai.OperationDescriptor;
import javax.media.jai.OperationRegistry;
import javax.media.jai.registry.RenderedRegistryMode;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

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

    /**
     * Dev mode loads the application again in a new class loader on every reload, while the JAI registry lives on in
     * the base class loader. Each load must replace the operations of the previous one, also several times in a row.
     */
    @Test
    public void registerOperationsReplacesOperationsFromAnotherClassLoader() throws Exception {
        JaiSetup.ensureRegistered();
        ClassLoader original = JaiSetup.class.getClassLoader();
        try {
            for (int reload = 1; reload <= 2; reload++) {
                var reloaded = new ReloadingClassLoader(original);
                Class<?> reloadedSetup = reloaded.loadClass(JaiSetup.class.getName());
                assertNotSame(JaiSetup.class, reloadedSetup);
                Method registerOperations = reloadedSetup.getDeclaredMethod("registerOperations");
                registerOperations.setAccessible(true);
                registerOperations.invoke(null);
                assertRegisteredOnceFrom(reloaded);
            }
        } finally {
            JaiSetup.registerOperations();
        }
        assertRegisteredOnceFrom(original);
    }

    /** Each of Symphony's operations is registered with a descriptor and a single factory from the given loader. */
    private static void assertRegisteredOnceFrom(ClassLoader loader) {
        OperationRegistry registry = JAI.getDefaultInstance().getOperationRegistry();
        for (String name : JaiSetup.operationNames()) {
            var descriptor = (OperationDescriptor) registry.getDescriptor(RenderedRegistryMode.MODE_NAME, name);
            assertSame(name, loader, descriptor.getClass().getClassLoader());
            List<?> factories = registry.getOrderedFactoryList(RenderedRegistryMode.MODE_NAME, name,
                "it.geosolutions.jaiext");
            assertEquals(name, 1, factories.size());
            assertSame(name, loader, factories.get(0).getClass().getClassLoader());
        }
    }

    /**
     * Loads JaiSetup, with any nested class, and the operation classes again from the same class files, as a dev-mode
     * reload does.
     */
    private static final class ReloadingClassLoader extends ClassLoader {
        ReloadingClassLoader(ClassLoader parent) {
            super("reload", parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!isReloaded(name))
                return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null)
                            throw new ClassNotFoundException(name);
                        byte[] bytes = in.readAllBytes();
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                if (resolve)
                    resolveClass(loaded);
                return loaded;
            }
        }

        private static boolean isReloaded(String name) {
            String setup = JaiSetup.class.getName();
            return name.equals(setup) || name.startsWith(setup + "$")
                || name.startsWith("se.havochvatten.symphony.calculation.jai.");
        }
    }
}
