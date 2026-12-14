package com.wurmmods.headinglock;

/**
 * The lock itself, kept free of game classes so it can be tested on its own.
 *
 * Headings use Wurm's vehicle convention: 0 = North, 90 = East, 180 = South,
 * 270 = West. A turn-right input raises the heading, turn-left lowers it.
 */
public final class HeadingLock {

    public static final class Step {
        public final boolean turnLeft;
        public final boolean turnRight;
        public final boolean setExact;

        Step(boolean turnLeft, boolean turnRight, boolean setExact) {
            this.turnLeft = turnLeft;
            this.turnRight = turnRight;
            this.setExact = setExact;
        }
    }

    private static final Step HOLD = new Step(false, false, false);
    private static final Step SET = new Step(false, false, true);
    private static final Step LEFT = new Step(true, false, false);
    private static final Step RIGHT = new Step(false, true, false);

    private boolean locked;
    private float target;
    /** The heading actually held. Same as target, except boats may crab into the wind. */
    private float aim;

    /** Locks onto the 45-degree heading nearest to the current one and returns it. */
    public float engage(float currentHeading) {
        target = nearest45(currentHeading);
        aim = target;
        locked = true;
        return target;
    }

    public void release() {
        locked = false;
    }

    public boolean isLocked() {
        return locked;
    }

    public float getTarget() {
        return target;
    }

    public float getAim() {
        return aim;
    }

    public void setAim(float aim) {
        this.aim = normalize(aim);
    }

    /**
     * Decides this tick's input. While more than {@code snapWindow} degrees off,
     * it turns with the game's normal turn step (only while moving, since a
     * stationary turn slides the vehicle sideways). Once inside the window it
     * asks for the exact heading to be set and sends no turn input, so the
     * heading is pinned to the target from then on.
     */
    public Step step(float currentHeading, boolean moving, float snapWindow) {
        if (!locked) {
            return HOLD;
        }
        float diff = signedDiff(aim, currentHeading);
        if (Math.abs(diff) <= snapWindow) {
            return diff == 0f ? HOLD : SET;
        }
        if (!moving) {
            return HOLD;
        }
        return diff > 0f ? RIGHT : LEFT;
    }

    public static float nearest45(float heading) {
        float n = normalize(heading);
        float t = Math.round(n / 45f) * 45f;
        return t >= 360f ? 0f : t;
    }

    /** Shortest signed angle from current to target, in (-180, 180]. */
    public static float signedDiff(float target, float current) {
        float d = normalize(target - current);
        return d > 180f ? d - 360f : d;
    }

    public static float normalize(float a) {
        a = a % 360f;
        if (a < 0f) {
            a += 360f;
        }
        return a >= 360f ? 0f : a;
    }
}
