package se.havochvatten.symphony.scenario;

import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import org.junit.Before;
import org.junit.Test;
import se.havochvatten.symphony.dto.FrontendErrorDto;
import se.havochvatten.symphony.service.ScenarioService;
import se.havochvatten.symphony.web.ScenarioREST;

import java.lang.reflect.Field;
import java.security.Principal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A failed scenario delete answers with a JSON error body, so the SPA's error popup has a message to show.
 */
public class ScenarioDeleteErrorsTest {
    private final ScenarioService service = mock(ScenarioService.class);
    private final SecurityContext sc = mock(SecurityContext.class);
    private final ScenarioREST rest = new ScenarioREST();

    @Before
    public void setUp() throws Exception {
        Principal user = () -> "testuser";
        when(sc.getUserPrincipal()).thenReturn(user);
        Field f = ScenarioREST.class.getDeclaredField("service");
        f.setAccessible(true);
        f.set(rest, service);
    }

    @Test
    public void unknownScenarioGives404WithMessage() {
        doThrow(new NotFoundException()).when(service).delete(any(), anyInt());

        Response r = rest.deleteScenarios(sc, "42");

        assertEquals(404, r.getStatus());
        assertJsonError(r, "SCENARIO_NOT_FOUND");
    }

    @Test
    public void foreignScenarioGives403WithMessage() {
        doThrow(new ForbiddenException("testuser")).when(service).delete(any(), anyInt());

        Response r = rest.deleteScenario(sc, 42);

        assertEquals(403, r.getStatus());
        assertJsonError(r, "SCENARIO_NOT_OWNED_BY_USER");
    }

    private static void assertJsonError(Response r, String code) {
        assertEquals(MediaType.APPLICATION_JSON_TYPE, r.getMediaType());
        assertTrue(r.getEntity() instanceof FrontendErrorDto);
        FrontendErrorDto body = (FrontendErrorDto) r.getEntity();
        assertEquals(code, body.getErrorCode());
        assertFalse(body.getErrorMessage().isBlank());
    }
}
