package se.havochvatten.symphony.quarkus;

import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import se.havochvatten.symphony.dto.CalculationResultSliceDto;
import se.havochvatten.symphony.dto.CompoundComparisonSlice;
import se.havochvatten.symphony.dto.MatrixSelection;
import se.havochvatten.symphony.entity.CalculationArea;
import se.havochvatten.symphony.entity.ReliabilityPartition;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hibernate validates the named HQL queries at boot, but not the native ones. Each native query runs once here, with
 * parameters bound as the application binds them, on rows it should find.
 */
@QuarkusTest
class NativeQueryTest {
    private static final String CMP_RESULT = "{\"1\": {\"calculationName\": \"First\"}, "
        + "\"4\": {\"calculationName\": \"Second\"}}";

    @Inject
    EntityManager em;

    private DbRows rows;

    @BeforeEach
    void rows() {
        rows = new DbRows(em);
    }

    @Test
    @TestTransaction
    void compoundComparisonFindByOwner() {
        int id = rows.compoundComparison(rows.baseline("Native baseline"), "Native comparison", CMP_RESULT);

        List<CompoundComparisonSlice> found = em.createNamedQuery("CompoundComparison.findByOwner",
                CompoundComparisonSlice.class)
            .setParameter("username", DbRows.OWNER)
            .getResultList();

        assertEquals(1, found.size());
        assertEquals(id, found.get(0).getId().intValue());
        assertEquals(List.of("First", "Second"), List.of(found.get(0).getCalculationNames()).stream().sorted().toList());
    }

    @Test
    @TestTransaction
    void findByOwnerAndBaseline() {
        int baseline = rows.baseline("Native baseline");
        int id = rows.compoundComparison(baseline, "Native comparison", CMP_RESULT);
        rows.compoundComparison(rows.baseline("Other baseline"), "Other comparison", CMP_RESULT);

        List<CompoundComparisonSlice> found = em.createNamedQuery("CompoundComparison.findByOwnerAndBaseline",
                CompoundComparisonSlice.class)
            .setParameter("username", DbRows.OWNER)
            .setParameter("baselineId", baseline)
            .getResultList();

        assertEquals(1, found.size());
        assertEquals(id, found.get(0).getId().intValue());
        assertEquals("Native comparison", found.get(0).getName());
    }

    @Test
    @TestTransaction
    void calculationResultFindCmpByOwner() {
        int baseline = rows.baseline("Native baseline");
        int id = rows.calculation(baseline, rows.snapshot(baseline), "Native calculation");

        List<CalculationResultSliceDto> found = em.createNamedQuery("CalculationResult.findCmpByOwner",
                CalculationResultSliceDto.class)
            .setParameter("username", DbRows.OWNER)
            .setParameter("operation", "CumulativeImpact")
            .getResultList();

        assertEquals(1, found.size());
        assertSlice(id, found.get(0));
    }

    @Test
    @TestTransaction
    void findCmpByOwnerAndBaseline() {
        int baseline = rows.baseline("Native baseline");
        int id = rows.calculation(baseline, rows.snapshot(baseline), "Native calculation");
        int other = rows.baseline("Other baseline");
        rows.calculation(other, rows.snapshot(other), "Other calculation");

        List<CalculationResultSliceDto> found = em.createNamedQuery("CalculationResult.findCmpByOwnerAndBaseline",
                CalculationResultSliceDto.class)
            .setParameter("username", DbRows.OWNER)
            .setParameter("operation", "CumulativeImpact")
            .setParameter("baselineId", baseline)
            .getResultList();

        assertEquals(1, found.size());
        assertSlice(id, found.get(0));
    }

    @Test
    @TestTransaction
    void sensitivityMatrixFindAllByBaselineNameAndOwner() {
        int matrix = rows.sensitivityMatrix(rows.baseline("Native baseline"), "Common matrix");

        List<MatrixSelection> found = em.createNamedQuery("SensitivityMatrix.findAllByBaselineNameAndOwner",
                MatrixSelection.class)
            .setParameter("name", "Native baseline")
            .setParameter("owner", DbRows.OWNER)
            .getResultList();

        assertEquals(1, found.size());
        assertEquals(matrix, found.get(0).getId());
        assertEquals("Common matrix", found.get(0).getName());
        assertTrue(found.get(0).isImmutable());
    }

    @Test
    @TestTransaction
    void scenarioAreaSetSinglePolygon() {
        int area = rows.scenarioArea(rows.scenario(rows.baseline("Native baseline")));
        assertNull(polygonType(area));

        int updated = em.createNamedQuery("ScenarioArea.setSinglePolygon")
            .setParameter("id", area)
            .executeUpdate();

        assertEquals(1, updated);
        assertEquals("ST_MultiPolygon", polygonType(area));
    }

    @Test
    @TestTransaction
    void scenarioAreasSetPolygon() {
        int scenario = rows.scenario(rows.baseline("Native baseline"));
        int first = rows.scenarioArea(scenario);
        int second = rows.scenarioArea(scenario);

        int updated = em.createNamedQuery("ScenarioAreas.setPolygon")
            .setParameter("scenarioId", scenario)
            .executeUpdate();

        assertEquals(2, updated);
        assertEquals("ST_MultiPolygon", polygonType(first));
        assertEquals("ST_MultiPolygon", polygonType(second));
    }

    @Test
    @TestTransaction
    void calculationAreaFindByScenarioArea() {
        int baseline = rows.baseline("Native baseline");
        int calculationArea = rows.calculationArea(rows.sensitivityMatrix(baseline, "Default matrix"), "Default area");
        int scenarioArea = rows.scenarioArea(rows.scenario(baseline));
        em.createNamedQuery("ScenarioArea.setSinglePolygon").setParameter("id", scenarioArea).executeUpdate();

        List<CalculationArea> found = em.createNamedQuery("CalculationArea.findByScenarioArea", CalculationArea.class)
            .setParameter("scenarioAreaId", scenarioArea)
            .setParameter("versionId", baseline)
            .getResultList();

        assertEquals(List.of(calculationArea), found.stream().map(CalculationArea::getId).toList());
    }

    @Test
    @TestTransaction
    void reliabilityPartitionFormulaLoads() {
        int partition = rows.reliabilityPartition(rows.band(rows.baseline("Native baseline")));
        em.clear();

        String polygon = em.find(ReliabilityPartition.class, partition).getPolygon();

        assertTrue(polygon.startsWith("{\"type\":\"MultiPolygon\""), polygon);
    }

    private String polygonType(int scenarioAreaId) {
        return (String) rows.single("SELECT ST_GeometryType(polygon) FROM scenarioarea WHERE id = :id",
            "id", scenarioAreaId);
    }

    private static void assertSlice(int id, CalculationResultSliceDto slice) {
        assertEquals(id, slice.getId());
        assertEquals("Native calculation", slice.getName());
        assertFalse(slice.isHasChanges());
        assertEquals(List.of(0, 1), slice.ecosystemsToInclude);
        assertEquals(List.of(0, 1), slice.pressuresToInclude);
        assertEquals("Polygon", slice.getGeometry().getGeometryType());
    }
}
