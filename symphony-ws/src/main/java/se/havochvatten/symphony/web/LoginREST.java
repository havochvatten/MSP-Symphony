package se.havochvatten.symphony.web;

import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.vertx.http.runtime.security.FormAuthenticationMechanism;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import se.havochvatten.symphony.dto.FrontendErrorDto;
import se.havochvatten.symphony.dto.UserDto;
import se.havochvatten.symphony.exception.SymphonyModelErrorCode;
import se.havochvatten.symphony.exception.SymphonyStandardAppException;
import se.havochvatten.symphony.service.PropertiesService;
import se.havochvatten.symphony.service.UserService;

import java.security.Principal;

/**
 * The login itself is Quarkus form authentication: the SPA posts the form to {@code /login}, which never reaches
 * this class. The answer sets the session cookie, and the SPA then asks {@link #getUser} who is logged in.
 */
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

    @Inject
    PropertiesService props;

    @ConfigProperty(name = "quarkus.http.auth.form.cookie-name", defaultValue = "quarkus-credential")
    String formCookieName;

    @Operation(summary = "Get already logged in user")
    @GET
    @Path("/getuser")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getUser(@Context RoutingContext routingContext) {
        LOG.debug("Trying to get user from session");
        if (identity.isAnonymous()) {
            return Response.status(Response.Status.UNAUTHORIZED).build();
        }
        Principal principal = identity.getPrincipal();
        if (!identity.hasRole(props.getProperty("symphony.user")) && !identity.hasRole(props.getProperty("symphony.admin"))) {
            LOG.warn("Authorization failed. User {} is not member of any allowed group.", principal.getName());
            clearFormCookie(routingContext);
            return Response.status(Response.Status.UNAUTHORIZED).build();
        }
        // there is an existing session, return it
        LOG.info("Getting user {} from session", principal.getName());
        try {
            UserDto user = userService.getUser(principal);
            return Response.ok(user).build();
        } catch (Exception e) {
            LOG.error("Error getting user from session", e);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(new FrontendErrorDto(SymphonyModelErrorCode.OTHER_ERROR.getErrorKey(), SymphonyModelErrorCode.OTHER_ERROR.getErrorMessage())).build();
        }
    }

    @Operation(summary = "Logout")
    @POST
    @Path("/logout")
    @Produces(MediaType.APPLICATION_JSON)
    public Response logout(@Context RoutingContext routingContext) {
        if (identity.isAnonymous()) {
            return Response.ok().build();
        }
        LOG.info("Logging out user {}", identity.getPrincipal().getName());
        clearFormCookie(routingContext);
        return Response.ok().build();
    }

    /**
     * Expires the session cookie, when this request was authenticated by it. FormAuthenticationMechanism.logout
     * needs what the form mechanism stored on the request, so it fails for a request authenticated otherwise
     * (Basic in the local build, {@code @TestSecurity} in tests), even if that request also carries the cookie.
     */
    private void clearFormCookie(RoutingContext routingContext) {
        if (routingContext.request().getCookie(formCookieName) != null
            && routingContext.get(HttpAuthenticationMechanism.class.getName()) instanceof FormAuthenticationMechanism) {
            FormAuthenticationMechanism.logout(routingContext);
        }
    }
}
