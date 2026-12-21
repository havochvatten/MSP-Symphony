package se.havochvatten.symphony.web;

import io.quarkus.security.identity.SecurityIdentity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.dto.FrontendErrorDto;
import se.havochvatten.symphony.dto.UserDto;
import se.havochvatten.symphony.exception.SymphonyModelErrorCode;
import se.havochvatten.symphony.exception.SymphonyStandardAppException;
import se.havochvatten.symphony.service.UserService;

import java.security.Principal;

@ApplicationScoped
@Transactional(rollbackOn = SymphonyStandardAppException.class)
@Path("/")
@Tag(name ="/")
public class LoginREST {
    private static final Logger LOG = LoggerFactory.getLogger(LoginREST.class);

    @Inject
    SecurityIdentity identity;

    @Inject
    UserService userService;

    @Operation(summary = "Get already logged in user")
    @GET
    @Path("/getuser")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getUser() {
        LOG.debug("Trying to get user from session");
        if (identity.isAnonymous()) {
            return Response.status(Response.Status.UNAUTHORIZED).build();
        } else {
            // there is an existing session, return it
            Principal principal = identity.getPrincipal();
            LOG.info("Getting user {} from session", principal.getName());
            try {
                UserDto user = userService.getUser(principal);
                return Response.ok(user).build();
            } catch (Exception e) {
                LOG.error("Error getting user from session", e);
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(new FrontendErrorDto(SymphonyModelErrorCode.OTHER_ERROR.getErrorKey(), SymphonyModelErrorCode.OTHER_ERROR.getErrorMessage())).build();
            }
        }
    }

    @Operation(summary = "Logout")
    @POST
    @Path("/logout")
    @Produces(MediaType.APPLICATION_JSON)
    public Response logout() {
        if (identity.isAnonymous()) {
            return Response.ok().build();
        }
        LOG.info("Logging out user {}", identity.getPrincipal().getName());
        return Response.ok().build();
    }
}
