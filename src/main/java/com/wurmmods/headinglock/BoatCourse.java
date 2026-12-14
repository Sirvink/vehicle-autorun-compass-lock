package com.wurmmods.headinglock;

import com.wurmonline.shared.util.MovementChecker;

/**
 * Boat course maths. A boat in Wurm Unlimited is pushed each tick by:
 *  - forward/autorun thrust along its heading (mountSpeed),
 *  - wind thrust along its heading, scaled by the sail angle to the wind,
 *  - a sideways wind drift in the wind's direction.
 * The drift makes the track over the water differ from the heading. This
 * finds the heading whose resulting track points at the compass target.
 */
public final class BoatCourse {

    /** Largest correction into the wind, in degrees. Wind drift alone never needs more than about 6. */
    public static final float MAX_CRAB = 15f;

    private BoatCourse() {
    }

    /** Bearing (0 = North, 90 = East) of the boat's per-tick push for a heading. */
    public static float trackFor(float heading, float forwardThrust, float windRotation, float windStrength,
            float windImpact, float diffWindX, float diffWindY) {
        double r = Math.toRadians(heading);
        double thrust = forwardThrust;
        float drX = 0f, drY = 0f;
        if (windImpact != 0f) {
            thrust += Math.abs(windStrength) * windImpact
                    * MovementChecker.getWindPower(windRotation - 180.0f, heading);
            drX = diffWindX * windImpact * 0.05f;
            drY = diffWindY * windImpact * 0.05f;
        }
        double vx = Math.sin(r) * thrust + drX;
        double vy = -Math.cos(r) * thrust + drY;
        if (vx * vx + vy * vy < 1e-12) {
            return heading;
        }
        return HeadingLock.normalize((float) Math.toDegrees(Math.atan2(vx, -vy)));
    }

    /**
     * Heading to hold so the track follows {@code target}. Searches up to
     * {@link #MAX_CRAB} degrees either side and prefers the smallest
     * correction. If no heading in that range gives the right track (for
     * example sailing straight into the wind), it simply holds the compass
     * heading itself.
     */
    public static float aimFor(float target, float forwardThrust, float windRotation, float windStrength,
            float windImpact, float diffWindX, float diffWindY) {
        float best = target;
        float bestErr = Math.abs(HeadingLock.signedDiff(target,
                trackFor(target, forwardThrust, windRotation, windStrength, windImpact, diffWindX, diffWindY)));
        if (bestErr < 0.01f) {
            return target;
        }
        for (int i = 1; i <= (int) (MAX_CRAB / 0.05f); i++) {
            for (int sign = -1; sign <= 1; sign += 2) {
                float h = HeadingLock.normalize(target + sign * i * 0.05f);
                float err = Math.abs(HeadingLock.signedDiff(target,
                        trackFor(h, forwardThrust, windRotation, windStrength, windImpact, diffWindX, diffWindY)));
                if (err < bestErr - 1e-4f) {
                    bestErr = err;
                    best = h;
                }
            }
            if (bestErr < 0.01f) {
                break;
            }
        }
        return bestErr <= 0.25f ? best : target;
    }
}
