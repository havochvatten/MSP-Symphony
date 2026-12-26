package se.havochvatten.symphony.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.security.PermitAll;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import se.havochvatten.symphony.exception.SymphonyStandardAppException;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import se.havochvatten.symphony.dto.SystemPropertiesDto;
import se.havochvatten.symphony.service.PropertiesService;

@ApplicationScoped
@Transactional(rollbackOn = SymphonyStandardAppException.class)
@Tag(name = "/systemproperties")
@PermitAll
@Path("systemproperties")
public class SystemPropertiesREST {
    @Inject
    private PropertiesService props;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public Response getSystemProperties() {
        boolean publicAccess = props.getPropertyAsBool("symphony.public_access", false);
        SystemPropertiesDto properties = new SystemPropertiesDto(publicAccess);
        return Response.ok(properties).build();
    }
}
