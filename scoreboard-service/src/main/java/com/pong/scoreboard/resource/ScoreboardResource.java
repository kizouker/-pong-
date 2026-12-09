package com.pong.scoreboard.resource;

import com.pong.scoreboard.api.ScoreboardApi;
import com.pong.scoreboard.model.MatchResultRequest;
import com.pong.scoreboard.service.ScoreboardService;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response;

public class ScoreboardResource implements ScoreboardApi {

    @Inject
    ScoreboardService scoreboardService;

    @Override
    public Response getRankings(Integer limit) {
        int resolvedLimit = limit != null ? limit : 20;
        return Response.ok(scoreboardService.getRankings(resolvedLimit)).build();
    }

    @Override
    public Response getRecentMatches(Integer limit) {
        int resolvedLimit = limit != null ? limit : 20;
        return Response.ok(scoreboardService.getRecentMatches(resolvedLimit)).build();
    }

    @Override
    public Response recordMatchResult(MatchResultRequest matchResultRequest) {
        return Response.status(Response.Status.CREATED)
                .entity(scoreboardService.recordMatchResult(matchResultRequest))
                .build();
    }
}
