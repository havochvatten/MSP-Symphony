package se.havochvatten.symphony.quarkus;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.geotools.coverage.grid.GridCoverage2D;
import org.junit.jupiter.api.Test;
import se.havochvatten.symphony.calculation.MatrixMask;
import se.havochvatten.symphony.calculation.Operations;
import se.havochvatten.symphony.calculation.TilePrefetch;
import se.havochvatten.symphony.calculation.jai.CIA.CumulativeImpactOp;

import javax.media.jai.ImageLayout;
import javax.media.jai.PlanarImage;
import java.awt.image.Raster;
import java.awt.image.RenderedImage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The production path of a calculation: the injected {@link Operations} runs the CumulativeImpact JAI operation
 * through GeoTools' coverage processor. In test mode the JAI registry file is not read, so this only passes if the
 * application registered its operations itself. The expected values are CumulativeImpactOpTest's single band case.
 */
@QuarkusTest
class JaiInQuarkusTest {

    @Inject
    Operations operations;

    @Test
    void cumulativeImpactThroughOperations() throws Exception {
        RenderedImage layer = Rasters.image("unittest/unit100-2x2.tif");
        GridCoverage2D coverage = Rasters.coverage("layer", layer);
        MatrixMask mask = mock(MatrixMask.class);
        when(mask.getRaster()).thenReturn(Rasters.image("unittest/passthrough-mask.tif").getData());

        GridCoverage2D result = operations.cumulativeImpact("CumulativeImpact", coverage, coverage,
            new int[]{0}, new int[]{0}, new double[][][]{{{}}, {{1.0}}}, new ImageLayout(layer), mask, null);

        // Runs the calculation, as CalcService does
        TilePrefetch.computeAllTiles((PlanarImage) result.getRenderedImage());
        Raster raster = result.getRenderedImage().getData();
        assertEquals(1, raster.getNumBands());
        assertArrayEquals(new int[]{10000, 0, 0, 10000}, raster.getSamples(0, 0, 2, 2, 0, new int[4]));
        double[][] matrix = (double[][]) result.getProperty(CumulativeImpactOp.IMPACT_MATRIX_PROPERTY_NAME);
        assertEquals(20000.0, matrix[0][0], 0.1);
    }
}
