package se.havochvatten.symphony.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.security.PermitAll;
import se.havochvatten.symphony.entity.NationalArea;
import se.havochvatten.symphony.exception.SymphonyStandardAppException;
import se.havochvatten.symphony.service.AreasService;
import se.havochvatten.symphony.service.PropertiesService;

import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.CacheControl;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import se.havochvatten.symphony.web.filter.PublicOrRestricted;

import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
@Transactional(rollbackOn = SymphonyStandardAppException.class)
@Tag(name = "/areas")
@Path("areas")
@RolesAllowed("GRP_SYMPHONY")
public class AreasREST {
    private static final Logger LOG = Logger.getLogger(AreasREST.class.getName());

    @Inject
    AreasService areasService;

    @Inject
    private PropertiesService props;

    private static final String TYPE_TYPES = "TYPES";
    private static final String TYPE_BOUNDARY = "BOUNDARY";

    private static final String COUNTRYCODE_PROPERTY = "areas.countrycode";

    @GET
    @Operation(summary = "JSON array with all types of areas")
    @Produces({MediaType.APPLICATION_JSON})
    public Response getAreaTypes() throws SymphonyStandardAppException {
        String countryCode = props.getProperty(COUNTRYCODE_PROPERTY);
        if (countryCode == null) {
            LOG.log(Level.SEVERE, () -> String.format("Fatal error: Mandatory %s property not set, returning empty areas!", COUNTRYCODE_PROPERTY));
            return Response.ok("[]").build(); // or some error
        }

        NationalArea areas = areasService.getNationalAreaByCountryAndType(countryCode, TYPE_TYPES);

        var cc = new CacheControl();
        cc.setMaxAge(WebUtil.ONE_YEAR_IN_SECONDS);
        return Response.ok(areas.getTypesJson()).cacheControl(cc).build();
    }

    @GET
    @Path("{type}")
    @Operation(summary = "JSON structure of all areas for given type")
    @Produces({MediaType.APPLICATION_JSON})
    public Response getAreas(@PathParam("type") String type) throws SymphonyStandardAppException {
        String countryCode = props.getProperty(COUNTRYCODE_PROPERTY);

        NationalArea areas = areasService.getNationalAreaByCountryAndType(countryCode,
				type);

        var cc = new CacheControl();
        cc.setMaxAge(WebUtil.ONE_YEAR_IN_SECONDS);
        return Response.ok(areas.getAreasJson()).cacheControl(cc).build();
    }

    @GET
    @Path("/boundary")
    @Operation(summary = "JSON polygons for country that user created areas must keep within (not cross)")
    @Produces({MediaType.APPLICATION_JSON})
    @PermitAll
    @PublicOrRestricted
    public Response getBoundaries() throws SymphonyStandardAppException {
        String countryCode = props.getProperty(COUNTRYCODE_PROPERTY);
        if (countryCode == null) {
            LOG.log(Level.SEVERE, () -> String.format("Fatal error: Mandatory %s property not set, unable to fetch boundary areas!", COUNTRYCODE_PROPERTY));
            throw new InternalServerErrorException("Server misconfiguration");
        }

        NationalArea areas = areasService.getNationalAreaByCountryAndType(countryCode,
            TYPE_BOUNDARY);

        var cc = new CacheControl();
        cc.setMaxAge(WebUtil.ONE_YEAR_IN_SECONDS);
        return Response.ok(areas.getAreasJson()).cacheControl(cc).build();
    }

    @GET
    @Path("/download")
    @Operation(summary = "Download areas as a .shp file bundle (.zip archive)")
    @Produces("application/octet-stream")
    public Response downloadAreas(@QueryParam("path") String path) throws SymphonyStandardAppException {
        String countryCode = props.getProperty(COUNTRYCODE_PROPERTY);
        String[] statePaths = path.split(",");

        if (statePaths.length == 0) {
            throw new BadRequestException("No state path provided");
        }

        Optional<AreasService.FileStruct> file = areasService.getAreaAsShapeFile(statePaths, countryCode);

        if (file.isEmpty()) {
            throw new NotFoundException("No areas found");
        }

        return Response.ok(file.get().content())
            .header("Content-Disposition", "attachment; filename=" + file.get().fileName())
            .build();
    }
}
