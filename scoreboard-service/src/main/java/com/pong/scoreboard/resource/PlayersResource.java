package com.pong.scoreboard.resource;

import com.pong.scoreboard.api.PlayersApi;
import com.pong.scoreboard.model.CreatePlayerRequest;
import com.pong.scoreboard.service.ScoreboardService;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;

public class PlayersResource implements PlayersApi {

    @Inject
    ScoreboardService scoreboardService;

    @Override
    public Response registerPlayer(CreatePlayerRequest createPlayerRequest) {
        return Response.status(Response.Status.CREATED)
                .entity(scoreboardService.registerPlayer(createPlayerRequest))
                .build();
    }

    @Override
    public Response getPlayerProfile(String playerId) {
        return Response.ok(scoreboardService.getPlayerProfile(playerId)).build();
    }
}
