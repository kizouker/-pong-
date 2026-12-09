package com.pong.scoreboard.resource;

import com.pong.scoreboard.model.ErrorResponse;
import com.pong.scoreboard.service.PlayerNotFoundException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Provider
public class GlobalExceptionMapper implements ExceptionMapper<RuntimeException> {

    @Override
    public Response toResponse(RuntimeException ex) {
        Response.Status status = switch (ex) {
            case PlayerNotFoundException ignored -> Response.Status.NOT_FOUND;
            case IllegalArgumentException ignored -> Response.Status.BAD_REQUEST;
            default -> Response.Status.INTERNAL_SERVER_ERROR;
        };

        ErrorResponse body = new ErrorResponse()
                .timestamp(OffsetDateTime.now(ZoneOffset.UTC))
                .status(status.getStatusCode())
                .error(status.getReasonPhrase())
                .message(ex.getMessage());

        return Response.status(status).entity(body).build();
    }
}
