package com.example.service;

import com.example.kafka.KafkaService;
import java.util.Map;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

@Path("/kafka")
@Produces(MediaType.APPLICATION_JSON + ";charset=UTF-8")
public class KafkaResource {
    @GET
    @Path("/status")
    public Response status() {
        try { return Response.ok(KafkaService.get().status()).build(); }
        catch (IllegalStateException ex) { return error(503, ex.getMessage()); }
    }

    @GET
    @Path("/messages")
    public Response messages() {
        try { return Response.ok(KafkaService.get().messages()).build(); }
        catch (IllegalStateException ex) { return error(503, ex.getMessage()); }
    }

    @POST
    @Path("/messages")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response publish(Map<String, Object> body) {
        try {
            if (body == null || !(body.get("expression") instanceof String)) {
                return error(400, "Нужно строковое поле expression.");
            }
            Object number = body.getOrDefault("producer", 1);
            if (!(number instanceof Number) || ((Number) number).doubleValue() != ((Number) number).intValue()) {
                return error(400, "Номер producer: 1 или 2.");
            }
            return Response.ok(KafkaService.get().publish((String) body.get("expression"),
                    ((Number) number).intValue())).build();
        } catch (IllegalArgumentException ex) {
            return error(400, ex.getMessage());
        } catch (Exception ex) {
            return error(503, "Не удалось отправить в Kafka. Проверьте адрес брокера и его запуск.");
        }
    }

    private Response error(int status, String message) {
        return Response.status(status).entity(Map.of("error", message)).build();
    }
}
