package com.pong.engine.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PongPhysicsTuningTest {

    @Test
    void deadzoneIgnoresTinyPhoneJitter() {
        assertEquals(0.0, PongPhysicsTuning.tiltToHorizontalVelocity(0.02));
        assertEquals(0.0, PongPhysicsTuning.tiltToHorizontalVelocity(-0.04));
    }

    @Test
    void tiltLeftIsNegativeAndTiltRightIsPositive() {
        assertTrue(PongPhysicsTuning.tiltToHorizontalVelocity(-0.6) < 0.0);
        assertTrue(PongPhysicsTuning.tiltToHorizontalVelocity(0.6) > 0.0);
    }

    @Test
    void centerHitProducesZeroHorizontalSpin() {
        assertEquals(0.0, PongPhysicsTuning.computeBounceVx(0.0));
    }
}
