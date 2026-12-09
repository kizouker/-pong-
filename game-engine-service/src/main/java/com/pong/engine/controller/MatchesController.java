package com.pong.engine.controller;

import com.pong.engine.api.MatchesApi;
import com.pong.engine.model.CreateMatchRequest;
import com.pong.engine.model.MatchSummary;
import com.pong.engine.service.MatchmakingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class MatchesController implements MatchesApi {

    private final MatchmakingService matchmakingService;

    public MatchesController(MatchmakingService matchmakingService) {
        this.matchmakingService = matchmakingService;
    }

    @Override
    public ResponseEntity<MatchSummary> createMatch(CreateMatchRequest createMatchRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(matchmakingService.createMatch(createMatchRequest));
    }

    @Override
    public ResponseEntity<List<MatchSummary>> listMatches() {
        return ResponseEntity.ok(matchmakingService.listMatches());
    }

    @Override
    public ResponseEntity<MatchSummary> getMatch(String matchId) {
        return matchmakingService.getMatch(matchId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
