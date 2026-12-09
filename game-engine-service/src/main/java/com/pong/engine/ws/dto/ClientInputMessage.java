package com.pong.engine.ws.dto;

/**
 * Mobile portrait controller input:
 * - TILT: continuous gyroscope roll in [-1.0, +1.0] (negative = tilt left, positive = tilt right)
 * - SET_X: direct normalized paddle center X in [0.0, 1.0] (touch drag fallback)
 * - MOVE_LEFT / MOVE_RIGHT / STOP: discrete button controls
 */
public record ClientInputMessage(
        InputType type,
        Double tilt,
        Double paddleX
) {
    public enum InputType {
        TILT,
        SET_X,
        MOVE_LEFT,
        MOVE_RIGHT,
        STOP,
        PING
    }
}
