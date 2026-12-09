package com.pong.engine.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pong.engine.game.GameRoom;
import com.pong.engine.service.MatchmakingService;
import com.pong.engine.ws.dto.ClientInputMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@Component
public class PongWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(PongWebSocketHandler.class);

    private final MatchmakingService matchmakingService;
    private final ObjectMapper objectMapper;

    public PongWebSocketHandler(MatchmakingService matchmakingService, ObjectMapper objectMapper) {
        this.matchmakingService = matchmakingService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String matchId = extractMatchId(session.getUri());
        String playerId = extractPlayerId(session);

        GameRoom room = matchmakingService.connectPlayer(matchId, playerId, session);
        if (room == null) {
            log.warn("Rejected WebSocket connection for player {} on match {} (full or finished)", playerId, matchId);
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Match is full or already finished"));
            return;
        }
        log.info("WebSocket connected: session={}, player={}, match={}", session.getId(), playerId, room.getMatchId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            ClientInputMessage input = objectMapper.readValue(message.getPayload(), ClientInputMessage.class);
            String playerId = matchmakingService.getPlayerIdForSession(session.getId());
            if (playerId == null) {
                return;
            }
            matchmakingService.getRoomForSession(session.getId())
                    .ifPresent(room -> room.handleInput(playerId, input));
        } catch (Exception ex) {
            log.debug("Ignoring malformed WebSocket input from session {}: {}", session.getId(), ex.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.info("WebSocket disconnected: session={}, status={}", session.getId(), status);
        matchmakingService.disconnectSession(session.getId());
    }

    private String extractMatchId(URI uri) {
        if (uri == null) {
            return null;
        }
        String path = uri.getPath();
        // Matches /ws/game/{matchId}
        if (path != null && path.startsWith("/ws/game/")) {
            String suffix = path.substring("/ws/game/".length());
            return suffix.isBlank() ? null : suffix;
        }
        return null;
    }

    private String extractPlayerId(WebSocketSession session) {
        String forwarded = session.getHandshakeHeaders().getFirst("X-Authenticated-Player-Id");
        if (StringUtils.hasText(forwarded)) {
            return forwarded;
        }
        if (session.getUri() != null) {
            String queryPlayerId = UriComponentsBuilder.fromUri(session.getUri())
                    .build()
                    .getQueryParams()
                    .getFirst("playerId");
            if (StringUtils.hasText(queryPlayerId)) {
                return queryPlayerId;
            }
        }
        return "guest-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
