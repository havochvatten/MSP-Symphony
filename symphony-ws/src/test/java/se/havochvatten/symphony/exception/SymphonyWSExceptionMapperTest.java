package se.havochvatten.symphony.exception;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SymphonyWSExceptionMapperTest {

    private final SymphonyWSExceptionMapper mapper = new SymphonyWSExceptionMapper();

    @Test
    void badRequestExceptionIs400() {
        assertEquals(400, mapper.toResponse(new BadRequestException()).getStatus());
    }

    /** What Quarkus REST throws for a body that is not valid JSON. */
    @Test
    void webApplicationExceptionWithStatus400Is400WithoutBody() {
        Response response = mapper.toResponse(new WebApplicationException(Response.Status.BAD_REQUEST));

        assertEquals(400, response.getStatus());
        assertFalse(response.hasEntity());
    }

    @Test
    void forbiddenExceptionIs500() {
        assertEquals(500, mapper.toResponse(new ForbiddenException()).getStatus());
    }
}
