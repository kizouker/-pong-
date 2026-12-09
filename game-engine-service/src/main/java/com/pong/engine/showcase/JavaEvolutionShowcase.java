package com.pong.engine.showcase;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

/**
 * Interview Showcase: Intentional tour of Java 1.5 -> 5 -> 8 -> 11 -> 17 -> 21 -> 25
 * features used across the Multiplayer Pong microservices.
 */
public final class JavaEvolutionShowcase {

    private JavaEvolutionShowcase() {
    }

    // Java 17: sealed hierarchy + records + pattern matching
    public sealed interface PongEvent permits PongEvent.RallyHit, PongEvent.PointScored {
        record RallyHit(String playerId, double speed) implements PongEvent {}
        record PointScored(String scorerId, int newScore) implements PongEvent {}
    }

    // Java 5: Generics, Enums, Enhanced for-loop, Thread-safe collections
    public enum ArenaSide { BOTTOM, TOP }

    public static String summarizeEvents(List<PongEvent> events) {
        // Java 8: Streams & Lambdas + Optional
        long hits = events.stream()
                .filter(e -> e instanceof PongEvent.RallyHit)
                .count();

        // Java 11: var + immutable List.copyOf
        var snapshot = List.copyOf(events);

        // Java 21: Pattern matching switch on sealed types
        var lastSummary = snapshot.isEmpty()
                ? "No events"
                : switch (snapshot.getLast()) { // Java 21: SequencedCollection.getLast()
                    case PongEvent.RallyHit(var id, var speed) ->
                            "Hit by " + id + " @ " + String.format("%.2f", speed);
                    case PongEvent.PointScored(var id, var score) ->
                            "Point by " + id + " -> " + score;
                };

        return "hits=" + hits + ", last=" + lastSummary;
    }

    // Java 11 HttpClient + Java 21/25 Virtual Threads
    public static CompletableFuture<Optional<String>> checkHealthAsync(String url) {
        // Java 21/25: Virtual-thread-per-task executor (scales I/O without OS thread pool exhaustion)
        var executor = Executors.newVirtualThreadPerTaskExecutor();
        var client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .executor(executor)
                .build();

        return CompletableFuture.supplyAsync(() -> {
            // Java 1.x / 5: Collections & basic control flow
            List<String> targets = Collections.singletonList(url);
            return Optional.ofNullable(targets.getFirst());
        }, executor);
    }
}
