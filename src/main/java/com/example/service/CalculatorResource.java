package com.example.service;

import java.math.BigDecimal;
import java.util.Map;
import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

@Path("/calculate")
public class CalculatorResource {
    @GET
    @Produces(MediaType.APPLICATION_JSON + ";charset=UTF-8")
    public Response calculate(@QueryParam("expression") String expression) {
        try {
            BigDecimal result = Calculator.calculate(expression);
            return Response.ok(Map.of("expression", expression, "result", result)).build();
        } catch (IllegalArgumentException ex) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", ex.getMessage())).build();
        }
    }
}
