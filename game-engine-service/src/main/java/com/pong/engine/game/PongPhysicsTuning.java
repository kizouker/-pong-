package com.pong.engine.game;

/**
 * INTERVIEWEE OWNERSHIP MODULE:
 * Customize the gyro-to-paddle response curve and paddle-hit spin physics here!
 * Working defaults are provided so the game runs out of the box for your demo.
 */
public final class PongPhysicsTuning {

    private static final double TILT_DEADZONE = 0.05;
    private static final double MAX_PADDLE_SPEED_PER_SEC = 1.15;
    private static final double MAX_BOUNCE_SPIN_VX = 0.75;

    private PongPhysicsTuning() {
    }

    /**
     * Converts normalized phone tilt [-1.0 .. +1.0] into horizontal paddle velocity.
     *
     * // INTERVIEWEE_OWNERSHIP_TODO:
     * // Experiment with a non-linear (quadratic/cubic) response curve for finer precision
     * // near center while keeping fast edge-to-edge saves.
     */
    public static double tiltToHorizontalVelocity(double rawTilt) {
        double clamped = Math.max(-1.0, Math.min(1.0, rawTilt));
        if (Math.abs(clamped) < TILT_DEADZONE) {
            return 0.0;
        }
        // Quadratic curve preserves sign while giving fine control for small tilts
        double curved = Math.copySign(clamped * clamped, clamped);
        return curved * MAX_PADDLE_SPEED_PER_SEC;
    }

    /**
     * Computes new horizontal ball velocity (vx) when hitting a paddle.
     *
     * @param hitOffset normalized [-1.0 .. +1.0] distance from paddle center
     */
    public static double computeBounceVx(double hitOffset) {
        double clamped = Math.max(-1.0, Math.min(1.0, hitOffset));
        return clamped * MAX_BOUNCE_SPIN_VX;
    }
}
