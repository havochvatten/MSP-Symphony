package se.havochvatten.symphony.security;

import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import se.havochvatten.symphony.quarkus.DbRows;
import se.havochvatten.symphony.service.PropertiesService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Role enforcement on every resource class with a role-protected GET, independent of the login mechanism: the
 * identities come from {@code @TestSecurity}. Anonymous callers and users without a Symphony role get 401, as an
 * authenticated user without the required role always has.
 */
@QuarkusTest
class RoleMatrixTest {

    /** One role-protected GET per resource class. They work with the rows below, except that there is no report. */
    static final Map<String, String> PROTECTED_GETS = new LinkedHashMap<>();

    static {
        PROTECTED_GETS.put("AreaTypeREST", "/service/areatype");
        PROTECTED_GETS.put("AreasREST", "/service/areas");
        PROTECTED_GETS.put("BaselineVersionServiceREST", "/service/baselineversion/active");
        PROTECTED_GETS.put("CalcAreaSensMatrixREST", "/service/calculationareasensmatrix");
        PROTECTED_GETS.put("CalculationAreaREST", "/service/calculationarea/all/ROLE_MATRIX");
        PROTECTED_GETS.put("CalculationParametersREST", "/service/calculationparams/areamatrix/ROLE_MATRIX/{area}");
        PROTECTED_GETS.put("CalculationREST", "/service/calculation/all");
        PROTECTED_GETS.put("CalibrationREST", "/service/calibration/percentile-value");
        PROTECTED_GETS.put("LegendREST", "/service/legend/ecosystem");
        PROTECTED_GETS.put("ReportREST", "/service/report/999999");
        PROTECTED_GETS.put("ScenarioREST", "/service/scenario");
        PROTECTED_GETS.put("SensMatrixREST", "/service/sensitivitymatrix/user/ROLE_MATRIX");
        PROTECTED_GETS.put("UserREST", "/service/user/area/all");
    }

    @Inject
    EntityManager em;

    @Inject
    PropertiesService props;

    private int areaTypes;
    private int baseline;
    private int scenario;
    private int area;

    @BeforeEach
    void insertRows() {
        QuarkusTransaction.requiringNew().run(() -> {
            var rows = new DbRows(em);
            areaTypes = rows.areaTypes(props.getProperty("areas.countrycode"));
            baseline = rows.baseline("ROLE_MATRIX");
            scenario = rows.scenario(baseline);
            area = rows.scenarioArea(scenario);
        });
    }

    @AfterEach
    void deleteRows() {
        QuarkusTransaction.requiringNew().run(() -> {
            delete("DELETE FROM scenarioarea WHERE id = :id", area);
            delete("DELETE FROM scenario WHERE id = :id", scenario);
            delete("DELETE FROM baselineversion WHERE bver_id = :id", baseline);
            delete("DELETE FROM nationalarea WHERE narea_id = :id", areaTypes);
        });
    }

    private void delete(String sql, int id) {
        em.createNativeQuery(sql).setParameter("id", id).executeUpdate();
    }

    @Test
    void anonymousGets401() {
        assertEveryGet(resource -> 401);
    }

    @Test
    @TestSecurity(user = "testnorole")
    void userWithoutRoleGets401() {
        assertEveryGet(resource -> 401);
    }

    @Test
    @TestSecurity(user = "testuser", roles = "GRP_SYMPHONY")
    void userGetsThrough() {
        assertEveryGet(resource -> resource.equals("ReportREST") ? 404 : 200);
    }

    @Test
    @TestSecurity(user = "testuser", roles = "GRP_SYMPHONY")
    void userOnAdminEndpointGets401() {
        int status = given()
            .contentType("application/json")
            .body("{\"name\": \"Role matrix\"}")
            .when().post("/service/areatype")
            .statusCode();

        assertEquals(401, status);
    }

    private void assertEveryGet(ToIntFunction<String> expectedStatus) {
        List<String> wrong = new ArrayList<>();
        PROTECTED_GETS.forEach((resource, path) -> {
            int status = given().when().get(path.replace("{area}", String.valueOf(area))).statusCode();
            int expected = expectedStatus.applyAsInt(resource);
            if (status != expected)
                wrong.add(resource + " GET " + path + " -> " + status + ", expected " + expected);
        });
        assertTrue(wrong.isEmpty(), wrong.toString());
    }
}
