package com.example.service;

import com.example.ejb.RemoteEjbClient;
import java.nio.file.Path;
import java.util.Map;
import javax.servlet.ServletContext;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Produces;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

@javax.ws.rs.Path("/ejb")
@Produces(MediaType.APPLICATION_JSON + ";charset=UTF-8")
public class RemoteEjbResource {
    @Context private ServletContext servlet;

    @GET
    @javax.ws.rs.Path("/status")
    public Response status() {
        try { return Response.ok(new RemoteEjbClient().status()).build(); }
        catch (Exception ex) { return error(503, "Не удалось прочитать настройки EJB."); }
    }

    @POST
    @javax.ws.rs.Path("/calculate")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response calculate(Map<String, Object> body) {
        if (body == null || !(body.get("expression") instanceof String expression)
                || expression.isBlank() || expression.length() > 500) {
            return error(400, "Введите выражение длиной от 1 до 500 символов.");
        }
        try {
            RemoteEjbClient client = new RemoteEjbClient();
            if (!client.enabled()) return error(503, "Remote EJB ещё не настроен. См. config/ejb.properties.");
            String classes = servlet.getRealPath("/WEB-INF/classes");
            if (classes == null) return error(503, "Для EJB-клиента разверните распакованный WAR в Tomcat.");
            String result = client.calculate(expression, Path.of(classes));
            return Response.ok(Map.of("expression", expression, "result", result, "source", "remote-ejb")).build();
        } catch (Exception ex) {
            return error(503, ex.getMessage() == null ? "Ошибка удалённого EJB." : ex.getMessage());
        }
    }

    private Response error(int status, String message) {
        return Response.status(status).entity(Map.of("error", message)).build();
    }
}
