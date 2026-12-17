package se.havochvatten.symphony.service;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import org.junit.Before;
import org.junit.Test;
import se.havochvatten.symphony.dto.FrontendErrorDto;
import se.havochvatten.symphony.web.UserREST;

import java.lang.reflect.Field;
import java.security.Principal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Confirming an import whose upload is gone answers 404 with a JSON error body, so the SPA's error popup has a
 * message to show. (Lives outside the web package, whose tests are the API tests.)
 */
public class GeoPackageImportConfirmErrorsTest {
    private final SecurityContext sc = mock(SecurityContext.class);
    private final UserREST rest = new UserREST();

    @Before
    public void setUp() throws Exception {
        Principal user = () -> "testuser";
        when(sc.getUserPrincipal()).thenReturn(user);
        Field f = UserREST.class.getDeclaredField("importStore");
        f.setAccessible(true);
        f.set(rest, new GeoPackageImportStore());
    }

    @Test
    public void unknownUploadKeyGives404WithMessage() throws Exception {
        Response r = rest.actuallyImportUserDefinedArea(sc, null, "no-such-key");

        assertEquals(404, r.getStatus());
        assertEquals(MediaType.APPLICATION_JSON_TYPE, r.getMediaType());
        assertTrue(r.getEntity() instanceof FrontendErrorDto);
        FrontendErrorDto body = (FrontendErrorDto) r.getEntity();
        assertEquals("GEOPACKAGE_UPLOAD_NOT_FOUND", body.getErrorCode());
        assertFalse(body.getErrorMessage().isBlank());
    }
}
