package com.pong.engine.ws.dto;

/**
 * Real-time vertical Pong arena state in normalized [0.0..1.0] coordinates.
 * BOTTOM player defends y = 0.96, TOP player defends y = 0.04.
 */
public record GameStateMessage(
        MessageType type,
        String matchId,
        String status,
        String yourSide,
        String player1Id,
        String player2Id,
        double ballX,
        double ballY,
        double ballVx,
        double ballVy,
        double bottomPaddleX,
        double topPaddleX,
        int bottomScore,
        int topScore,
        String winnerId,
        long timestampMs,
        String message
) {
    public enum MessageType {
        WAITING,
        MATCH_START,
        STATE_UPDATE,
        GOAL,
        GAME_OVER,
        OPPONENT_DISCONNECTED,
        PONG,
        ERROR
    }
}
