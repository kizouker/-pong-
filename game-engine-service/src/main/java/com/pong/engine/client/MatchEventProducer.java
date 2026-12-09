package com.pong.engine.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pong.engine.client.ScoreboardClient.MatchResultPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes completed match events to Kafka topic `pong.match-completed`
 * with matchId as the partition key, falling back to REST if Kafka is disabled or unavailable.
 */
@Component
public class MatchEventProducer {

    private static final Logger log = LoggerFactory.getLogger(MatchEventProducer.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final ScoreboardClient scoreboardClient;
    private final boolean kafkaEnabled;
    private final String topic;

    public MatchEventProducer(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            ScoreboardClient scoreboardClient,
            @Value("${pong.kafka.enabled:true}") boolean kafkaEnabled,
            @Value("${pong.kafka.topic:pong.match-completed}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.scoreboardClient = scoreboardClient;
        this.kafkaEnabled = kafkaEnabled;
        this.topic = topic;
    }

    public void publishMatchCompleted(MatchResultPayload payload) {
        if (!kafkaEnabled) {
            scoreboardClient.reportMatchResultAsync(payload);
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            kafkaTemplate.send(topic, payload.matchId(), json)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.warn("Kafka publish failed for match {}, falling back to REST: {}",
                                    payload.matchId(), ex.getMessage());
                            scoreboardClient.reportMatchResultAsync(payload);
                        } else {
                            log.info("Published match {} result to Kafka topic {} (partition={}, offset={})",
                                    payload.matchId(),
                                    topic,
                                    result.getRecordMetadata().partition(),
                                    result.getRecordMetadata().offset());
                        }
                    });
        } catch (Exception ex) {
            log.warn("Failed to serialize/send Kafka event for match {}, falling back to REST: {}",
                    payload.matchId(), ex.getMessage());
            scoreboardClient.reportMatchResultAsync(payload);
        }
    }
}
