package com.pong.engine.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pong.engine.client.ScoreboardClient;
import com.pong.engine.game.GameRoom;
import com.pong.engine.model.CreateMatchRequest;
import com.pong.engine.model.MatchSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketSession;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

@Service
public class MatchmakingService {

    private static final Logger log = LoggerFactory.getLogger(MatchmakingService.class);

    private final Map<String, GameRoom> rooms = new ConcurrentHashMap<>();
    private final Map<String, String> sessionToMatchId = new ConcurrentHashMap<>();
    private final Map<String, String> sessionToPlayerId = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<String> openWaitingMatchIds = new ConcurrentLinkedQueue<>();

    private final int defaultWinningScore;
    private final int tickRateHz;
    private final ObjectMapper objectMapper;
    private final ScoreboardClient scoreboardClient;

    public MatchmakingService(
            @Value("${game.winning-score:7}") int defaultWinningScore,
            @Value("${game.tick-rate-hz:60}") int tickRateHz,
            ObjectMapper objectMapper,
            ScoreboardClient scoreboardClient) {
        this.defaultWinningScore = defaultWinningScore;
        this.tickRateHz = tickRateHz;
        this.objectMapper = objectMapper;
        this.scoreboardClient = scoreboardClient;
    }

    public MatchSummary createMatch(CreateMatchRequest request) {
        int winningScore = request.getWinningScore() != null
                ? request.getWinningScore()
                : defaultWinningScore;
        String matchId = UUID.randomUUID().toString();
        GameRoom room = createRoom(matchId, winningScore);
        openWaitingMatchIds.offer(matchId);
        log.info("Created match {} (requested by {})", matchId, request.getPlayerId());
        return toSummary(room);
    }

    public Optional<MatchSummary> getMatch(String matchId) {
        return Optional.ofNullable(rooms.get(matchId)).map(this::toSummary);
    }

    public List<MatchSummary> listMatches() {
        return rooms.values().stream()
                .map(this::toSummary)
                .toList();
    }

    /**
     * Joins an explicit matchId, or auto-pairs the player into a waiting match (creating one if none exist).
     */
    public synchronized GameRoom connectPlayer(String requestedMatchId, String playerId, WebSocketSession session) {
        GameRoom targetRoom;
        if (requestedMatchId != null && !requestedMatchId.isBlank()) {
            targetRoom = rooms.get(requestedMatchId);
            if (targetRoom == null) {
                targetRoom = createRoom(requestedMatchId, defaultWinningScore);
            }
        } else {
            targetRoom = findOrCreateOpenRoom();
        }

        boolean joined = targetRoom.joinPlayer(playerId, session);
        if (!joined) {
            // Room is full or finished; create a fresh waiting room for auto-matchmaking
            if (requestedMatchId == null || requestedMatchId.isBlank()) {
                targetRoom = createRoom(UUID.randomUUID().toString(), defaultWinningScore);
                openWaitingMatchIds.offer(targetRoom.getMatchId());
                targetRoom.joinPlayer(playerId, session);
            } else {
                return null;
            }
        }

        sessionToMatchId.put(session.getId(), targetRoom.getMatchId());
        sessionToPlayerId.put(session.getId(), playerId);
        return targetRoom;
    }

    public Optional<GameRoom> getRoomForSession(String sessionId) {
        String matchId = sessionToMatchId.get(sessionId);
        return matchId == null ? Optional.empty() : Optional.ofNullable(rooms.get(matchId));
    }

    public String getPlayerIdForSession(String sessionId) {
        return sessionToPlayerId.get(sessionId);
    }

    public void disconnectSession(String sessionId) {
        String matchId = sessionToMatchId.remove(sessionId);
        String playerId = sessionToPlayerId.remove(sessionId);
        if (matchId != null && playerId != null) {
            GameRoom room = rooms.get(matchId);
            if (room != null) {
                room.handleDisconnect(playerId);
            }
        }
    }

    private GameRoom findOrCreateOpenRoom() {
        while (!openWaitingMatchIds.isEmpty()) {
            String candidateId = openWaitingMatchIds.peek();
            GameRoom candidate = rooms.get(candidateId);
            if (candidate != null && "WAITING".equals(candidate.getStatus()) && candidate.getPlayer2Id() == null) {
                if (candidate.getPlayer1Id() != null) {
                    // Second player will fill this room, so remove from waiting queue
                    openWaitingMatchIds.poll();
                }
                return candidate;
            }
            openWaitingMatchIds.poll();
        }
        String newId = UUID.randomUUID().toString();
        GameRoom room = createRoom(newId, defaultWinningScore);
        openWaitingMatchIds.offer(newId);
        return room;
    }

    private GameRoom createRoom(String matchId, int winningScore) {
        GameRoom room = new GameRoom(
                matchId,
                winningScore,
                tickRateHz,
                objectMapper,
                payload -> scoreboardClient.reportMatchResultAsync(payload)
        );
        rooms.put(matchId, room);
        return room;
    }

    private MatchSummary toSummary(GameRoom room) {
        return new MatchSummary()
                .matchId(room.getMatchId())
                .status(MatchSummary.StatusEnum.fromValue(room.getStatus()))
                .player1Id(room.getPlayer1Id())
                .player2Id(room.getPlayer2Id())
                .leftScore(room.getLeftScore())
                .rightScore(room.getRightScore())
                .winningScore(room.getWinningScore())
                .winnerId(room.getWinnerId())
                .websocketPath("/ws/game/" + room.getMatchId());
    }
}
