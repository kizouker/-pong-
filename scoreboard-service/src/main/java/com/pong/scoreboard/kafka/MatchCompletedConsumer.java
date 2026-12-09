package com.pong.scoreboard.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pong.scoreboard.model.MatchResultRequest;
import com.pong.scoreboard.service.ScoreboardService;
import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.jboss.logging.Logger;

/**
 * Consumes completed match events from Kafka topic `pong.match-completed`
 * and persists results + Elo updates idempotently via ScoreboardService.
 */
@ApplicationScoped
public class MatchCompletedConsumer {

    private static final Logger LOG = Logger.getLogger(MatchCompletedConsumer.class);

    @Inject
    ObjectMapper objectMapper;

    @Inject
    ScoreboardService scoreboardService;

    @Incoming("match-completed")
    @Blocking
    public void onMatchCompleted(String payload) {
        try {
            MatchResultRequest request = objectMapper.readValue(payload, MatchResultRequest.class);
            scoreboardService.recordMatchResult(request);
            LOG.infof("Consumed Kafka match-completed event for match %s (winner=%s)",
                    request.getMatchId(), request.getWinnerId());
        } catch (Exception ex) {
            LOG.errorf(ex, "Failed to process Kafka match-completed payload: %s", payload);
        }
    }
}
