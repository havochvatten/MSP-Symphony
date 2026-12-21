package se.havochvatten.symphony.quarkus;

import org.geotools.coverage.grid.GridCoverage2D;
import org.geotools.coverage.grid.GridCoverageFactory;
import org.geotools.geometry.jts.ReferencedEnvelope;
import org.geotools.referencing.CRS;

import javax.imageio.ImageIO;
import java.awt.image.RenderedImage;
import java.io.IOException;
import java.io.InputStream;

/** Small images and coverages to calculate with. */
final class Rasters {
    private Rasters() {
    }

    static RenderedImage image(String resource) throws IOException {
        try (InputStream in = Rasters.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null)
                throw new IllegalStateException("missing test resource " + resource);
            return ImageIO.read(in);
        }
    }

    /** The image as a coverage in EPSG:3035, the CRS of the data layers, one metre per pixel. */
    static GridCoverage2D coverage(String name, RenderedImage image) throws Exception {
        var envelope = new ReferencedEnvelope(0, image.getWidth(), 0, image.getHeight(), CRS.decode("EPSG:3035", true));
        return new GridCoverageFactory().create(name, image, envelope);
    }
}
