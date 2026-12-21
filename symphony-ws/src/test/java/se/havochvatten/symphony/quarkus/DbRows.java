package se.havochvatten.symphony.quarkus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

/**
 * Inserts rows with plain SQL, like the rows the application finds in an existing database. Table names are not
 * schema-qualified, as in the application's own native queries, so they rely on the database's search path. Call it
 * inside the test's transaction, so that nothing is left behind.
 */
public final class DbRows {
    static final String OWNER = "testuser";
    /** A small square, as a GeoJSON geometry in WGS 84. */
    static final String SQUARE = "{\"type\": \"Polygon\", \"coordinates\": "
        + "[[[11.0, 57.0], [11.5, 57.0], [11.5, 57.5], [11.0, 57.5], [11.0, 57.0]]]}";

    private final EntityManager em;

    public DbRows(EntityManager em) {
        this.em = em;
    }

    public int baseline(String name) {
        return insert("INSERT INTO baselineversion (bver_name, bver_validfrom, bver_ecofilepath, bver_presfilepath) "
            + "VALUES (:name, DATE '2019-01-01', 'ecocomponents.tif', 'pressures.tif') RETURNING bver_id",
            "name", name);
    }

    int snapshot(int baselineId) {
        return insert("INSERT INTO scenariosnapshot (baselineid, changes, ecosystems, name, normalization_type, "
            + "normalization_userdefinedvalue, owner, pressures, \"timestamp\", polygon, areas, area_matrix_map) "
            + "VALUES (:baseline, cast(:changes as json), ARRAY[0, 1], 'Snapshot', 0, 0, :owner, ARRAY[0, 1], "
            + "now(), cast(:polygon as json), cast(:areas as json), ARRAY[[1, 10], [2, 20]]) RETURNING id",
            "baseline", baselineId, "changes", "{\"baseChanges\": {}, \"areaChanges\": {}}", "owner", OWNER,
            "polygon", SQUARE, "areas", "{}");
    }

    int calculation(int baselineId, int snapshotId, String name) {
        return insert("INSERT INTO calculationresult (cares_baselinecalculation, cares_calculationname, "
            + "cares_impactmatrix, cares_owner, cares_timestamp, cares_bver_id, scenariosnapshot_id, cares_op) "
            + "VALUES (false, :name, ARRAY[[1.0, 2.0]], :owner, now(), :baseline, :snapshot, 'CumulativeImpact') "
            + "RETURNING cares_id",
            "name", name, "owner", OWNER, "baseline", baselineId, "snapshot", snapshotId);
    }

    /** A calculation with a stored image, made the given number of days ago. */
    int calculationWithImage(int baselineId, int snapshotId, String name, int ageDays) {
        return insert("INSERT INTO calculationresult (cares_baselinecalculation, cares_calculationname, "
            + "cares_impactmatrix, cares_owner, cares_timestamp, cares_bver_id, scenariosnapshot_id, cares_op, "
            + "cares_geotiff) "
            + "VALUES (false, :name, ARRAY[[1.0, 2.0]], :owner, now() - make_interval(days => :age), :baseline, "
            + ":snapshot, 'CumulativeImpact', decode('49492a00', 'hex')) RETURNING cares_id",
            "name", name, "owner", OWNER, "age", ageDays, "baseline", baselineId, "snapshot", snapshotId);
    }

    int compoundComparison(int baselineId, String name, String result) {
        return insert("INSERT INTO compoundcomparison (baseline_id, cmp_name, cmp_calculations, cmp_result, "
            + "cmp_owner, cmp_timestamp) VALUES (:baseline, :name, ARRAY[4, 1], cast(:result as json), :owner, now()) "
            + "RETURNING id",
            "baseline", baselineId, "name", name, "result", result, "owner", OWNER);
    }

    int sensitivityMatrix(int baselineId, String name) {
        return insert("INSERT INTO sensitivitymatrix (sensm_name, sensm_bver_id) VALUES (:name, :baseline) "
            + "RETURNING sensm_id",
            "name", name, "baseline", baselineId);
    }

    /** A default calculation area of the matrix, covering {@link #SQUARE}. */
    int calculationArea(int matrixId, String name) {
        int area = insert("INSERT INTO calculationarea (carea_name, carea_default, carea_default_sensm_id) "
            + "VALUES (:name, true, :matrix) RETURNING carea_id",
            "name", name, "matrix", matrixId);
        insert("INSERT INTO capolygon (cap_carea_id, cap_polygon, pg_polygon) "
            + "VALUES (:area, :polygon, ST_Multi(ST_GeomFromGeoJSON(:polygon))) RETURNING cap_id",
            "area", area, "polygon", SQUARE);
        return area;
    }

    public int scenario(int baselineId) {
        return insert("INSERT INTO scenario (baselineid, ecosystems, name, normalization_type, "
            + "normalization_userdefinedvalue, owner, pressures, \"timestamp\") "
            + "VALUES (:baseline, ARRAY[0], 'Scenario', 0, 0, :owner, ARRAY[0], now()) RETURNING id",
            "baseline", baselineId, "owner", OWNER);
    }

    /** A scenario area whose feature is {@link #SQUARE}, with its PostGIS polygon not yet set. */
    public int scenarioArea(int scenarioId) {
        return insert("INSERT INTO scenarioarea (feature, scenario) VALUES (cast(:feature as json), :scenario) "
            + "RETURNING id",
            "feature", "{\"type\": \"Feature\", \"properties\": {\"name\": \"Area\"}, \"geometry\": " + SQUARE + "}",
            "scenario", scenarioId);
    }

    /** The area types of a country. There are none. */
    public int areaTypes(String countryCode) {
        return insert("INSERT INTO nationalarea (narea_countryiso3, narea_type, narea_types) "
            + "VALUES (:country, 'TYPES', '[]') RETURNING narea_id",
            "country", countryCode);
    }

    int band(int baselineId) {
        return insert("INSERT INTO meta_bands (metaband_bver_id, metaband_category, metaband_number) "
            + "VALUES (:baseline, 'ECOSYSTEM', 0) RETURNING metaband_id",
            "baseline", baselineId);
    }

    int reliabilityPartition(int bandId) {
        return insert("INSERT INTO reliabilitypartition (rp_metaband_id, rp_value, rp_polygon) "
            + "VALUES (:band, 2, ST_Multi(ST_GeomFromGeoJSON(:polygon))) RETURNING rp_id",
            "band", bandId, "polygon", SQUARE);
    }

    Object single(String sql, Object... namesAndValues) {
        return bind(em.createNativeQuery(sql), namesAndValues).getSingleResult();
    }

    private int insert(String sql, Object... namesAndValues) {
        return ((Number) single(sql, namesAndValues)).intValue();
    }

    private static Query bind(Query query, Object... namesAndValues) {
        for (int i = 0; i < namesAndValues.length; i += 2)
            query.setParameter((String) namesAndValues[i], namesAndValues[i + 1]);
        return query;
    }
}
