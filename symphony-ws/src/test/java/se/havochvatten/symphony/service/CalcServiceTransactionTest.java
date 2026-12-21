package se.havochvatten.symphony.service;

import jakarta.persistence.EntityManager;
import org.geotools.coverage.grid.GridCoverage2D;
import org.geotools.coverage.grid.GridCoverageFactory;
import org.geotools.geometry.jts.ReferencedEnvelope;
import org.geotools.referencing.crs.DefaultGeographicCRS;
import org.junit.Test;
import se.havochvatten.symphony.calculation.jai.CIA.CumulativeImpactOp;
import se.havochvatten.symphony.entity.CalculationResult;

import java.util.Map;
import java.util.function.Supplier;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The REQUIRES_NEW blocks of {@link CalcService} must not call an interceptable method of the bean itself:
 * the class-level NOT_SUPPORTED would suspend the new transaction for that call on Weld and on ArC alike.
 */
public class CalcServiceTransactionTest {

    /** Runs the work as the REQUIRES_NEW interceptor would, and tells whether a block is running. */
    static class FlaggingNewTransaction extends NewTransaction {
        boolean inTransaction;

        @Override
        public <T> T call(Supplier<T> work) {
            inTransaction = true;
            try {
                return work.get();
            } finally {
                inTransaction = false;
            }
        }

        @Override
        public void run(Runnable work) {
            call(() -> {
                work.run();
                return null;
            });
        }
    }

    @Test
    public void updateCalculationDataReadsAndWritesTheRowInItsOwnTransaction() {
        var tx = new FlaggingNewTransaction();
        var stored = new CalculationResult();
        var em = mock(EntityManager.class);
        when(em.find(CalculationResult.class, 7)).thenAnswer(invocation -> {
            assertTrue("the row must be read inside the new transaction", tx.inTransaction);
            return stored;
        });

        CalcService service = new CalcService() {
            @Override
            public CalculationResult getCalculation(Integer id) {
                throw new AssertionError("getCalculation is intercepted (NOT_SUPPORTED) and must not be called on "
                    + "this inside a NewTransaction block");
            }
        };
        service.em = em;
        service.newTransaction = tx;
        service.props = mock(PropertiesService.class);

        double[][] impactMatrix = {{1.0, 2.0}, {3.0, 4.0}};
        service.updateCalculationData(7, coverage2x2(impactMatrix));

        verify(em).merge(same(stored));
        assertNotNull("raster stored", stored.getRasterData());
        assertSame(impactMatrix, stored.getImpactMatrix());
        assertNotNull("timestamp set", stored.getTimestamp());
    }

    private static GridCoverage2D coverage2x2(double[][] impactMatrix) {
        var factory = new GridCoverageFactory();
        var plain = factory.create("test", new float[][]{{1f, 2f}, {3f, 4f}},
            new ReferencedEnvelope(0, 2, 0, 2, DefaultGeographicCRS.WGS84));
        return factory.create("test", plain.getRenderedImage(), plain.getEnvelope(), plain.getSampleDimensions(),
            null, Map.of(CumulativeImpactOp.IMPACT_MATRIX_PROPERTY_NAME, impactMatrix));
    }
}
