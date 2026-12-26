package se.havochvatten.symphony.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import se.havochvatten.symphony.dto.FrontendErrorDto;
import se.havochvatten.symphony.exception.SymphonyModelErrorCode;
import se.havochvatten.symphony.exception.SymphonyStandardAppException;
import se.havochvatten.symphony.service.CalculationAreaService;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;

@ApplicationScoped
@Transactional(rollbackOn = SymphonyStandardAppException.class)
// TODO Move to se/havochvatten/symphony/web/CalcAreaSensMatrixREST.java?
@Tag(name = "/calculationparams")
@Path("calculationparams")
public class CalculationParametersREST {
    @Inject
    CalculationAreaService calculationAreaService;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Get a selection of possible matrices for a given scenario area")
    @Path("areamatrix/{baselineName}/{areaId}")
    @RolesAllowed("GRP_SYMPHONY")
    public Response getAreaMatrix(@Context SecurityContext sc,
                                  @PathParam("baselineName") String baselineName,
                                  @PathParam("areaId") int areaId) {
        if (sc.getUserPrincipal() == null)
            throw new NotAuthorizedException("Null principal");
        try {
            return Response.ok(calculationAreaService.areaSelect(baselineName, areaId, sc.getUserPrincipal()))
                    .build();
        } catch (Exception ex) {
            return areaMatrixErrorResponse(ex);
        }
    }

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Get a list of possible matrices for each area within a given scenario")
    @Path("areamatrices/{baselineName}/{scenarioId}")
    @RolesAllowed("GRP_SYMPHONY")
    public Response getAreaMatrices(@Context SecurityContext sc,
									@PathParam("baselineName") String baselineName,
                                    @PathParam("scenarioId") int scenarioId) {
        if (sc.getUserPrincipal() == null)
            throw new NotAuthorizedException("Null principal");
        try {
            return Response.ok(calculationAreaService.scenarioAreaSelect(baselineName, scenarioId, sc.getUserPrincipal()))
                    .build();
        } catch (Exception ex) {
            return areaMatrixErrorResponse(ex);
        }
    }

    private static Response areaMatrixErrorResponse(Exception ex) {
        if (ex instanceof SymphonyStandardAppException ssx) {
            if (ssx.getErrorCode() == SymphonyModelErrorCode.NO_DEFAULT_MATRIX_FOUND) {
                return Response.status(Response.Status.NOT_FOUND)
                    .entity(new FrontendErrorDto(ssx.getErrorCode().getErrorKey(), ssx.getErrorCode().getErrorMessage()))
                    .build();
            }
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                .entity(new FrontendErrorDto(ssx.getErrorCode().getErrorKey(), ssx.getErrorCode().getErrorMessage()))
                .build();
        } else {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                .entity(new FrontendErrorDto("Exception thrown", "Error querying area matrices"))
                .build();
        }
    }
}
