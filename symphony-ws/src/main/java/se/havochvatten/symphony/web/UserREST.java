package se.havochvatten.symphony.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.commons.io.IOUtils;
import org.geotools.geopkg.GeoPackage;
import org.jboss.resteasy.plugins.providers.multipart.InputPart;
import org.jboss.resteasy.plugins.providers.multipart.MultipartFormDataInput;
import se.havochvatten.symphony.dto.AreaImportResponse;
import se.havochvatten.symphony.dto.FrontendErrorDto;
import se.havochvatten.symphony.dto.UserDefinedAreaDto;
import se.havochvatten.symphony.exception.SymphonyModelErrorCode;
import se.havochvatten.symphony.exception.SymphonyStandardAppException;
import se.havochvatten.symphony.service.GeoPackageImportStore;
import se.havochvatten.symphony.service.UserService;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import static se.havochvatten.symphony.web.WebUtil.noPrincipalStr;

@Stateless
@Tag(name = "/userdefinedarea")
@Path("user")
public class UserREST {
    private static final Logger LOG = Logger.getLogger(UserREST.class.getName());
    private static final java.nio.file.Path TEMP_DIR = Paths.get(System.getProperty("java.io.tmpdir"));

    @Inject
    UserService userService;

    @Inject
    GeoPackageImportStore importStore;

    @GET
    @Path("/area/all")
    @Operation(summary = "List all user defined areas belonging to logged in user")
    @Produces({MediaType.APPLICATION_JSON}) // GeoJSON polygons
    @RolesAllowed("GRP_SYMPHONY")
    public Response findAllByOwner(@Context SecurityContext sc) throws SymphonyStandardAppException {
        if (sc.getUserPrincipal() == null)
            throw new NotAuthorizedException(noPrincipalStr);

        List<UserDefinedAreaDto> userDefinedAreas =
                userService.findAllUserDefinedAreasByOwner(sc.getUserPrincipal());
        return Response.ok(userDefinedAreas).build();
    }

    @POST
    @Path("/area")
    @Operation(summary = "Create new user defined area - GeoJSON polygons")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @RolesAllowed("GRP_SYMPHONY")
    public Response createUserDefinedArea(@Context SecurityContext sc, @Context UriInfo uriInfo,
                                          UserDefinedAreaDto userDefinedAreaDto) throws SymphonyStandardAppException {
        if (sc.getUserPrincipal() == null)
            throw new NotAuthorizedException(noPrincipalStr);

        userDefinedAreaDto = userService.createUserDefinedArea(sc.getUserPrincipal(),
                userDefinedAreaDto);
        URI uri = uriInfo.getAbsolutePathBuilder().path(String.valueOf(userDefinedAreaDto.getId())).build();
        return Response.created(uri).entity(userDefinedAreaDto).build();
    }

    @POST
    @Path("/area/import")
    @Operation(summary = "Submit a GeoPackage for inspection with intent to have it imported")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @RolesAllowed("GRP_SYMPHONY")
    public Response uploadAndInspectUserDefinedArea(@Context SecurityContext sc,
                                                    MultipartFormDataInput input)
        throws SymphonyStandardAppException, IOException {

        var map = input.getFormDataMap();
        if (!map.containsKey("package"))
            throw new BadRequestException();

        var parts = map.get("package");
        InputPart part = parts.get(0);
        LOG.info(() -> "Received file: "+getFilenameFromHeader(part.getHeaders()));
        // TODO: verify content-type?

        // Write received file to a tempfile since GeoPackage constructor can only take file objects
        java.nio.file.Path packagePath = null;
        File packageFile;
        try {
            InputStream inputStream = part.getBody(InputStream.class, null);
            byte[] bytes = IOUtils.toByteArray(inputStream);
            packagePath = Files.createTempFile(TEMP_DIR, null, null);
            packageFile = packagePath.toFile();
            WebUtil.writeFile(bytes, packageFile);
        } catch (IOException e) {
            if (packagePath != null)
                Files.deleteIfExists(packagePath);
            throw new SymphonyStandardAppException(SymphonyModelErrorCode.GEOPACKAGE_OPEN_ERROR);
        }

        try {
            var dto = userService.inspectGeoPackage(packageFile);
            importStore.put(sc.getUserPrincipal().getName(), dto.key, packagePath);
            return Response.ok(dto).build();
        } catch (SymphonyStandardAppException|java.lang.reflect.UndeclaredThrowableException e) {
            Files.delete(packagePath);
            throw e;
        }
    }

    @PUT
    @Path("/area/import/{key}")
    @Operation(summary = "Confirm import of previously uploaded GeoPackage")
    @Produces(MediaType.APPLICATION_JSON)
    @RolesAllowed("GRP_SYMPHONY")
    public Response actuallyImportUserDefinedArea(@Context SecurityContext sc,
                                                  @Context UriInfo uriInfo,
                                                  @PathParam("key") String key)
        throws SymphonyStandardAppException {
        var stored = importStore.take(sc.getUserPrincipal().getName(), key);
        if (stored.isEmpty()) {
            // The same JSON body as SymphonyWSExceptionMapper, so the SPA's error popup can show errorMessage
            var code = SymphonyModelErrorCode.GEOPACKAGE_UPLOAD_NOT_FOUND;
            return Response.status(Response.Status.NOT_FOUND)
                .entity(new FrontendErrorDto(code.getErrorKey(), code.getErrorMessage()))
                .type(MediaType.APPLICATION_JSON_TYPE)
                .build();
        }
        var pkgPath = stored.get();

        AreaImportResponse response;
        try (var pkg = new GeoPackage(pkgPath.toFile())) {
            LOG.log(Level.INFO,
                () -> String.format("Importing uploaded GeoPackage %s for user %s", pkgPath, sc.getUserPrincipal().getName()));
            response = userService.importUserDefinedAreaFromPackage(sc.getUserPrincipal(), pkg);
        } catch (IOException e) {
            throw new SymphonyStandardAppException(SymphonyModelErrorCode.GEOPACKAGE_READ_FEATURE_FAILURE);
        } finally {
            // The upload is single use: it is gone from the store, so remove the file whatever the outcome
            deleteQuietly(pkgPath);
        }

        return Response.status(201).entity(response).build();
    }

    private static void deleteQuietly(java.nio.file.Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            LOG.log(Level.WARNING, e, () -> "Could not delete imported GeoPackage " + path);
        }
    }

    /**
     * header sample
     * {
     * 	Content-Type=[image/png],
     * 	Content-Disposition=[form-data; name="file"; filename="filename.extension"]
     * }
     *
     * Copied from https://mkyong.com/webservices/jax-rs/file-upload-example-in-resteasy/
     **/
    private String getFilenameFromHeader(MultivaluedMap<String, String> header) {
        String[] contentDisposition = header.getFirst("Content-Disposition").split(";");
        for (String filename : contentDisposition) {
            if ((filename.trim().startsWith("filename"))) {
                String[] name = filename.split("=");
                return name[1].trim().replace("\"", "");
            }
        }
        return null;
    }

    @PUT
    @Path("/area/{id}")
    @Operation(summary = "Update user defined area - GeoJSON polygons")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @RolesAllowed("GRP_SYMPHONY")
    public Response updateUserDefinedArea(@Context SecurityContext sc, @PathParam("id") Integer id,
                                          UserDefinedAreaDto userDefinedAreaDto) throws SymphonyStandardAppException {
        if (sc.getUserPrincipal() == null)
            throw new NotAuthorizedException(noPrincipalStr);

        userDefinedAreaDto = userService.updateUserDefinedArea(sc.getUserPrincipal(),
                userDefinedAreaDto);
        return Response.ok(userDefinedAreaDto).build();
    }

    @DELETE
    @Operation(summary = "Delete user defined area")
    @Path("/area/{id}")
    @Produces(MediaType.APPLICATION_JSON)
    @RolesAllowed("GRP_SYMPHONY")
    public Response deleteUserDefinedArea(@Context SecurityContext sc, @PathParam("id") Integer id) throws SymphonyStandardAppException {
        return deleteUserDefinedAreas(sc, String.valueOf(id));
    }

    @DELETE
    @Operation(summary = "Delete user defined area")
    @Path("/area")
    @Produces(MediaType.APPLICATION_JSON)
    @RolesAllowed("GRP_SYMPHONY")
    public Response deleteUserDefinedAreas(@Context SecurityContext sc, @QueryParam("ids") String ids) throws SymphonyStandardAppException {
        Principal principal = sc.getUserPrincipal();

        if (sc.getUserPrincipal() == null)
            throw new NotAuthorizedException(noPrincipalStr);

        try {
            int[] idArray = WebUtil.intArrayParam(ids);
            for(int id : idArray) {
                userService.delete(principal, id);
            }
            return Response.noContent().build();
        } catch (SymphonyStandardAppException e) {
            return Response.status(Response.Status.NOT_FOUND).entity(e.getMessage()).build();
        }
    }

    @PUT
    @Path("/settings")
    @Operation(summary = "Update user settings")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @RolesAllowed("GRP_SYMPHONY")
    public Response updateUserSettings(@Context SecurityContext sc, Map<String, Object> settings) {
        if (sc.getUserPrincipal() == null)
            throw new NotAuthorizedException(noPrincipalStr);

        try {
            userService.updateUserSettings(sc.getUserPrincipal(), settings);
            return Response.ok().build();
        } catch (SymphonyStandardAppException e) {
            if (e.getErrorCode() == SymphonyModelErrorCode.BASELINE_VERSION_NOT_FOUND) {
                return Response.status(Response.Status.NOT_FOUND).entity(e).build();
            }
            if (e.getErrorCode() == SymphonyModelErrorCode.OTHER_ERROR) {
                return Response.status(Response.Status.BAD_REQUEST).entity(e).build();
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR).entity(e).build();
        }
    }

}
