package com.pong.engine.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;

/**
 * Inter-service client that reports completed Pong match results to the Scoreboard Service.
 */
@Component
public class ScoreboardClient {

    private static final Logger log = LoggerFactory.getLogger(ScoreboardClient.class);

    private final RestClient restClient;

    public ScoreboardClient(@Value("${scoreboard.base-url:http://localhost:8082}") String scoreboardBaseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(scoreboardBaseUrl)
                .build();
    }

    public CompletableFuture<Void> reportMatchResultAsync(MatchResultPayload payload) {
        return CompletableFuture.runAsync(() -> {
            try {
                restClient.post()
                        .uri("/api/v1/scoreboard/matches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payload)
                        .retrieve()
                        .toBodilessEntity();
                log.info("Reported match {} result to Scoreboard Service (winner: {})",
                        payload.matchId(), payload.winnerId());
            } catch (Exception ex) {
                log.error("Failed to report match {} result to Scoreboard Service: {}",
                        payload.matchId(), ex.getMessage(), ex);
            }
        });
    }

    public record MatchResultPayload(
            String matchId,
            String player1Id,
            String player2Id,
            int player1Score,
            int player2Score,
            String winnerId,
            int durationSeconds,
            OffsetDateTime finishedAt
    ) {
    }
}
