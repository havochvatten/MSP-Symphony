package se.havochvatten.symphony.quarkus;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import se.havochvatten.symphony.calculation.ComparisonResult;
import se.havochvatten.symphony.entity.BaselineVersion;
import se.havochvatten.symphony.entity.CalculationResult;
import se.havochvatten.symphony.entity.CompoundComparison;
import se.havochvatten.symphony.entity.ScenarioSnapshot;
import se.havochvatten.symphony.entity.UserSettings;
import se.havochvatten.symphony.mapper.BaselineVersionDtoMapper;
import se.havochvatten.symphony.service.CalcService;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The array and JSON columns, written and read through Hibernate on the production schema, and the one date column.
 * Each test runs in a transaction that is rolled back.
 */
@QuarkusTest
class PersistenceRoundTripTest {
    /**
     * cmp_result of a multi-comparison that the application wrote when it ran on WildFly, as PostgreSQL returns it.
     * Calculation names are replaced and the arrays shortened; the text is still in PostgreSQL's normalised jsonb form.
     */
    private static final String STORED_CMP_RESULT = resource("db/compoundcomparison-cmp_result.json");
    private static final double DELTA = 1e-9;

    @Inject
    EntityManager em;

    @Inject
    ObjectMapper restMapper;

    private DbRows rows;

    @BeforeEach
    void rows() {
        rows = new DbRows(em);
    }

    @Test
    @TestTransaction
    void calculationResultRoundTripsImpactMatrix() {
        int baseline = rows.baseline("Round trip baseline");
        int snapshot = rows.snapshot(baseline);
        double[][] matrix = {{1.5, 2}, {3, 4.25}, {0, 7}};

        var calculation = new CalculationResult();
        calculation.setOwner(DbRows.OWNER);
        calculation.setCalculationName("Round trip");
        calculation.setTimestamp(new Date());
        calculation.setOperationName(CalcService.OPERATION_CUMULATIVE);
        calculation.setBaselineVersion(em.find(BaselineVersion.class, baseline));
        calculation.setScenarioSnapshot(em.find(ScenarioSnapshot.class, snapshot));
        calculation.setImpactMatrix(matrix);
        em.persist(calculation);
        em.flush();
        em.clear();

        double[][] read = em.find(CalculationResult.class, calculation.getId()).getImpactMatrix();
        assertEquals(matrix.length, read.length);
        for (int row = 0; row < matrix.length; row++)
            assertArrayEquals(matrix[row], read[row], DELTA);
        assertEquals("{{1.5,2},{3,4.25},{0,7}}",
            rows.single("SELECT cares_impactmatrix::text FROM calculationresult WHERE cares_id = :id",
                "id", calculation.getId()));
    }

    @Test
    @TestTransaction
    void scenarioSnapshotRoundTripsIntMatrix() {
        int snapshot = rows.snapshot(rows.baseline("Round trip baseline"));

        ScenarioSnapshot read = em.find(ScenarioSnapshot.class, snapshot);
        assertEquals(Map.of(1, 10, 2, 20), read.getAreaMatrixMap());

        var written = new LinkedHashMap<Integer, Integer>();
        written.put(3, 30);
        written.put(4, 40);
        read.setAreaMatrixMap(written);
        em.flush();
        em.clear();

        assertEquals(written, em.find(ScenarioSnapshot.class, snapshot).getAreaMatrixMap());
        assertEquals("{{3,30},{4,40}}",
            rows.single("SELECT area_matrix_map::text FROM scenariosnapshot WHERE id = :id", "id", snapshot));
    }

    @Test
    @TestTransaction
    void jsonNodeColumnRoundTrips() throws IOException {
        var settings = new UserSettings();
        settings.setUser("round-trip-user");
        var values = new LinkedHashMap<String, Object>();
        values.put("favourites", List.of(3, 1, 2));
        values.put("language", "sv");
        values.put("map", Map.of("zoom", 7.5));
        settings.setSettings(values);
        em.persist(settings);
        em.flush();
        em.clear();

        JsonNode read = em.find(UserSettings.class, "round-trip-user").getSettings();
        assertEquals(new ObjectMapper().readTree("{\"favourites\": [3, 1, 2], \"language\": \"sv\", "
            + "\"map\": {\"zoom\": 7.5}}"), read);
        assertEquals("{\"map\": {\"zoom\": 7.5}, \"language\": \"sv\", \"favourites\": [3, 1, 2]}",
            rows.single("SELECT settings::text FROM usersettings WHERE \"user\" = :user", "user", "round-trip-user"));
    }

    @Test
    @TestTransaction
    void compoundComparisonReadsTodaysStoredJson() {
        int baseline = rows.baseline("Round trip baseline");
        int id = rows.compoundComparison(baseline, "Stored comparison", STORED_CMP_RESULT);
        em.clear();

        CompoundComparison comparison = em.find(CompoundComparison.class, id);
        Map<Integer, ComparisonResult> result = comparison.getResult();
        assertEquals(List.of(1, 4), result.keySet().stream().sorted().toList());

        ComparisonResult a = result.get(1);
        assertEquals("Beräkning A", a.getCalculationName());
        assertTrue(a.isPlanar());
        assertEquals(505624999.9893261, a.getArea_m2(), DELTA);
        assertEquals(1228576424.0, a.getCumulativeTotal(), DELTA);
        assertEquals(0.0, a.getCumulativeTotalDiff(), DELTA);
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5}, a.getIncludedEcosystems());
        assertArrayEquals(new int[]{0, 1, 2, 3, 4, 5, 6, 7}, a.getIncludedPressures());
        assertEquals(8, a.getBaseline().length);
        assertArrayEquals(new double[]{11482.0, 17280.0, 537426.0, 4499162.0, 3440.0, 458065.0},
            a.getBaseline()[1], DELTA);
        assertArrayEquals(new double[6], a.getResult()[7], DELTA);
        assertEquals(new ComparisonResult.ComparisonTotal(0.0, 15113373.0), a.getTotalPerPressure().get(1));
        assertEquals(new ComparisonResult.ComparisonTotal(0.0, 267781604.0), a.getTotalPerEcosystem().get(3));
        assertEquals(351755.0, a.getStatisticsBaseline().max(), DELTA);
        assertEquals(151863.58763906057, a.getStatisticsBaseline().average(), DELTA);
        assertEquals(8090, a.getStatisticsBaseline().pixels());
        assertEquals(0, a.getStatisticsBaseline().histogram().length);

        ComparisonResult b = result.get(4);
        assertEquals("Beräkning B", b.getCalculationName());
        assertEquals(129582021.0, b.getBaseline()[1][3], DELTA);
        assertEquals(4752.0, b.getStatisticsDiff().min(), DELTA);
        assertEquals(55698, b.getStatisticsDiff().pixels());
    }

    @Test
    @TestTransaction
    void compoundComparisonWritesTodaysShape() throws IOException {
        int baseline = rows.baseline("Round trip baseline");
        Map<Integer, ComparisonResult> value =
            new ObjectMapper().readValue(STORED_CMP_RESULT, new TypeReference<LinkedHashMap<Integer, ComparisonResult>>() {});

        var comparison = new CompoundComparison(em.find(BaselineVersion.class, baseline), "Written comparison",
            DbRows.OWNER, new int[]{4, 1}, new Date());
        value.forEach(comparison::setCmpResultForCalculation);
        em.persist(comparison);
        em.flush();

        assertNotNull(comparison.getId());
        assertEquals(STORED_CMP_RESULT,
            rows.single("SELECT cmp_result::text FROM compoundcomparison WHERE id = :id", "id", comparison.getId()));
    }

    /** A date without a time of day, which the frontend gets as epoch milliseconds. */
    @Test
    @TestTransaction
    void baselineIsValidFromADate() {
        BaselineVersion baseline = em.find(BaselineVersion.class, rows.baseline("Dated baseline"));

        var validFrom = java.sql.Date.valueOf("2019-01-01");
        assertEquals(java.sql.Date.class, baseline.getValidFrom().getClass());
        assertEquals(validFrom, baseline.getValidFrom());
        JsonNode json = restMapper.valueToTree(BaselineVersionDtoMapper.mapEntityToDto(baseline));
        assertEquals(String.valueOf(validFrom.getTime()), json.get("validFrom").toString());
    }

    private static String resource(String name) {
        try (InputStream in = PersistenceRoundTripTest.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null)
                throw new IllegalStateException("missing test resource " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
