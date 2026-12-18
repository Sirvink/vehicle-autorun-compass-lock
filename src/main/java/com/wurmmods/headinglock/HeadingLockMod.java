/*
 * Vehicle Auto-Run Compass Lock - a Wurm Unlimited client mod.
 *
 * Double-tap "move forward" while driving a land vehicle (cart, wagon,
 * ridden horse, etc.) to snap onto the nearest exact 45-degree compass
 * heading (N, NE, E, SE, S, SW, W, NW). The heading then stays put until
 * you steer with the turn keys.
 *
 * Why this does not wobble like earlier attempts:
 * In Wurm Unlimited a vehicle's heading is a single number inside the
 * movement checker (MovementChecker.vehicleRotation). It only ever changes
 * when a turn key is held; nothing makes it drift on its own. Earlier mods
 * steered toward a target by tapping the turn keys whenever the heading was
 * "off", but a turn key always moves the heading by whole degrees (3 per tick
 * at first), so a fractional target can never be hit and the mod keeps
 * correcting back and forth.
 *
 * This mod turns with the normal turn steps (exactly what the server also
 * simulates) until the heading is within 1.5 degrees of the target, then sets
 * the last fraction directly and stops sending turn input. After that the
 * heading is held at the exact value every tick, so there is nothing to
 * correct and no visible wobble.
 *
 * Public domain / Unlicense.
 */
package com.wurmmods.headinglock;

import java.util.Properties;
import java.util.logging.Logger;

import com.wurmonline.client.console.ActionClass;
import com.wurmonline.client.renderer.gui.HeadsUpDisplay;
import com.wurmonline.shared.util.MovementChecker;

import javassist.CannotCompileException;
import javassist.CtClass;
import javassist.CtMethod;
import javassist.NotFoundException;
import javassist.expr.ExprEditor;
import javassist.expr.MethodCall;

import org.gotti.wurmunlimited.modloader.classhooks.HookException;
import org.gotti.wurmunlimited.modloader.classhooks.HookManager;
import org.gotti.wurmunlimited.modloader.interfaces.Configurable;
import org.gotti.wurmunlimited.modloader.interfaces.Initable;
import org.gotti.wurmunlimited.modloader.interfaces.Versioned;
import org.gotti.wurmunlimited.modloader.interfaces.WurmClientMod;
import org.gotti.wurmunlimited.modsupport.console.ConsoleListener;
import org.gotti.wurmunlimited.modsupport.console.ModConsole;

public class HeadingLockMod implements WurmClientMod, Initable, Configurable, ConsoleListener, Versioned {

    private static final Logger LOG = Logger.getLogger(HeadingLockMod.class.getName());
    private static final String VERSION = "1.2.1";
    private static final String[] NAMES = { "North", "North-East", "East", "South-East",
            "South", "South-West", "West", "North-West" };

    // Settings (headinglock.properties)
    private boolean enabled = true;
    private long doubleTapMs = 350;
    private boolean includeBoats = true;
    private boolean showMessages = true;
    private boolean autorunOnLock = true;
    /** Boats: steer slightly into the wind so the track over the water stays on the compass line. */
    private boolean boatHoldTrack = true;
    /** Below this many degrees off target the last fraction is set directly. */
    private float snapWindow = 1.5f;

    // State
    private final HeadingLock lock = new HeadingLock();
    private long lastForwardPress;
    private volatile boolean lockRequested;
    private volatile boolean statusRequested;
    /** Autorun should be switched on once the forward key is let go. */
    private volatile boolean autorunPending;
    /** Wind conditions the current boat aim was worked out for. */
    private float windKey = Float.NaN;

    /** The loaded mod. The patched client code calls into it through this field. */
    public static volatile HeadingLockMod INSTANCE;
    private static final String CALL = "com.wurmmods.headinglock.HeadingLockMod";

    public HeadingLockMod() {
        INSTANCE = this;
    }

    // ------------------------------------------------------------------ hooks

    @Override
    public void init() {
        try {
            HookManager hm = HookManager.getInstance();
            CtClass playerObj = hm.getClassPool().getCtClass("com.wurmonline.client.game.PlayerObj");
            patch(playerObj);
        } catch (Throwable e) {
            // Never stop the game from starting: log it and run without the lock.
            enabled = false;
            LOG.log(java.util.logging.Level.SEVERE, "Vehicle Auto-Run Compass Lock could not patch the client and is disabled", e);
            return;
        }
        ModConsole.addConsoleListener(this);
        LOG.info("Vehicle Auto-Run Compass Lock " + VERSION + " loaded");
    }

    /** Applies the two code changes to PlayerObj. Kept separate so it can be tested offline. */
    public static void patch(CtClass playerObj) throws NotFoundException, CannotCompileException {
        // 1. See every key press so a double tap of "move forward" can be detected.
        CtMethod toggleKey = playerObj.getDeclaredMethod("toggleKey");
        toggleKey.insertBefore(CALL + ".onKeyStatic($1, $2, "
                + "this.keys.contains($1) || this.tempKeys.contains($1));");

        // 2. In the movement tick, let the lock decide the turn bits that go to
        //    the movement checker and to the server.
        CtMethod gametick = playerObj.getDeclaredMethod("gametick");
        // 3. Switch on autorun after a lock. This runs before the game's own
        //    "forward or back key held cancels autorun" check, and only fires
        //    once neither key is held, so the game keeps it on.
        gametick.insertBefore("if (" + CALL + ".autorunStatic("
                + "this.keys.contains(com.wurmonline.client.console.ActionClass.MOVE_FORWARD) || "
                + "this.keys.contains(com.wurmonline.client.console.ActionClass.MOVE_BACK))) { this.autoRun = true; }");
        final int[] count = { 0 };
        gametick.instrument(new ExprEditor() {
            @Override
            public void edit(MethodCall m) throws CannotCompileException {
                if (m.getClassName().equals("com.wurmonline.shared.util.MovementChecker")
                        && m.getMethodName().equals("buildBitmap")) {
                    // Keep a real buildBitmap call in gametick (fed with our bits) instead
                    // of replacing it outright. Other mods that wrap the same call, such as
                    // Sklo Graphics' hold-X align, find nothing to hook if it is gone, and
                    // the mod loader patches mods in alphabetical order, so "headinglock"
                    // goes before "skloGraphics".
                    m.replace("{ byte _hl = " + CALL + ".tickStatic(this.movementChecker, "
                            + "this.isCarrierController && this.carrierCreature != null, "
                            + "this.worldused.getHud(), $1, $2, $3, $4);"
                            + " $_ = $proceed((_hl & 1) != 0, (_hl & 2) != 0, (_hl & 4) != 0, (_hl & 8) != 0); }");
                    count[0]++;
                }
            }
        });
        if (count[0] != 1) {
            throw new HookException("Vehicle Auto-Run Compass Lock: expected 1 buildBitmap call in PlayerObj.gametick, found " + count[0]);
        }
    }

    /** Entry point from the patched PlayerObj.toggleKey. Never throws into the game. */
    public static void onKeyStatic(ActionClass key, boolean down, boolean alreadyDown) {
        HeadingLockMod mod = INSTANCE;
        if (mod == null) {
            return;
        }
        try {
            mod.onKey(key, down, alreadyDown);
        } catch (Throwable t) {
            LOG.warning("Vehicle Auto-Run Compass Lock key handler failed: " + t);
        }
    }

    /** Entry point from the patched PlayerObj.gametick. Falls back to normal input on any error. */
    public static byte tickStatic(MovementChecker mc, boolean controlling, HeadsUpDisplay hud,
            boolean forward, boolean back, boolean left, boolean right) {
        HeadingLockMod mod = INSTANCE;
        if (mod != null) {
            try {
                return mod.tick(mc, controlling, hud, forward, back, left, right);
            } catch (Throwable t) {
                LOG.warning("Vehicle Auto-Run Compass Lock tick failed, turning the lock off: " + t);
                mod.enabled = false;
            }
        }
        return MovementChecker.buildBitmap(forward, back, left, right);
    }

    /** Entry point from the patched PlayerObj.gametick: true means "turn autorun on now". */
    public static boolean autorunStatic(boolean moveKeyHeld) {
        HeadingLockMod mod = INSTANCE;
        if (mod == null || !mod.autorunPending || moveKeyHeld) {
            return false;
        }
        mod.autorunPending = false;
        return mod.enabled && mod.lock.isLocked();
    }

    public void onKey(ActionClass key, boolean down, boolean alreadyDown) {
        if (!enabled || key != ActionClass.MOVE_FORWARD || !down || alreadyDown) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastForwardPress <= doubleTapMs) {
            lockRequested = true;
            lastForwardPress = 0;
        } else {
            lastForwardPress = now;
        }
    }

    public byte tick(MovementChecker mc, boolean controlling, HeadsUpDisplay hud,
            boolean forward, boolean back, boolean left, boolean right) {
        boolean driving = controlling && mc != null && (includeBoats || !mc.commandingBoat);
        boolean request = lockRequested;
        lockRequested = false;

        if (!enabled || !driving) {
            if (lock.isLocked()) {
                lock.release();
            }
            autorunPending = false;
            return MovementChecker.buildBitmap(forward, back, left, right);
        }

        if (statusRequested) {
            statusRequested = false;
            message(hud, lock.isLocked()
                    ? "Heading lock: holding " + describe(lock.getTarget())
                    : "Heading lock: off (vehicle heading " + String.format("%.2f", mc.getVehicleRotation()) + ")");
        }

        if (request) {
            float target = lock.engage(mc.getVehicleRotation());
            message(hud, "Heading locked: " + describe(target));
            windKey = Float.NaN;
            autorunPending = autorunOnLock;
        }

        if (!lock.isLocked()) {
            return MovementChecker.buildBitmap(forward, back, left, right);
        }

        if (left || right) {
            // The driver is steering: hand control back.
            lock.release();
            autorunPending = false;
            message(hud, "Heading lock released");
            return MovementChecker.buildBitmap(forward, back, left, right);
        }

        boolean boat = mc.commandingBoat;
        if (boat) {
            updateBoatAim(mc, forward);
        }
        // Boats turn 1 degree per tick, so they can get within half a degree with
        // ordinary turn input before the last fraction is set.
        HeadingLock.Step step = lock.step(mc.getVehicleRotation(), forward || back || boat,
                boat ? 0.5f : snapWindow);
        if (step.setExact) {
            mc.setVehicleRotation(lock.getAim());
        }
        return MovementChecker.buildBitmap(forward, back, step.turnLeft, step.turnRight);
    }

    /**
     * Works out which heading makes a boat's track over the water follow the
     * locked compass line, using the same wind sums as the game. This is only
     * redone when the wind (or forward/autorun) changes, so the aim is steady
     * and the boat does not weave.
     */
    private void updateBoatAim(MovementChecker mc, boolean forward) {
        float key = mc.getWindRotation() * 31f + mc.getWindStrength() * 7f + mc.getWindImpact() * 3f
                + mc.diffWindX * 11f + mc.diffWindY * 13f + mc.getMountSpeed() * 17f + (forward ? 1f : 0f);
        if (key == windKey) {
            return;
        }
        windKey = key;
        float target = lock.getTarget();
        if (!boatHoldTrack) {
            lock.setAim(target);
            return;
        }
        float aim = BoatCourse.aimFor(target, forward ? mc.getMountSpeed() : 0f, mc.getWindRotation(),
                mc.getWindStrength(), mc.getWindImpact(), mc.diffWindX, mc.diffWindY);
        lock.setAim(aim);
    }

    // --------------------------------------------------------------- helpers

    static String describe(float heading) {
        int idx = Math.round(HeadingLock.normalize(heading) / 45f) % 8;
        return NAMES[idx] + " (" + Math.round(heading) + "°)";
    }

    private void message(HeadsUpDisplay hud, String text) {
        if (showMessages && hud != null) {
            try {
                hud.textMessage(":Event", 0.6f, 0.9f, 1.0f, text);
            } catch (Throwable t) {
                LOG.info(text);
            }
        }
    }

    // --------------------------------------------------------- config / console

    @Override
    public void configure(Properties p) {
        enabled = Boolean.parseBoolean(p.getProperty("enabled", Boolean.toString(enabled)));
        doubleTapMs = Long.parseLong(p.getProperty("doubleTapMs", Long.toString(doubleTapMs)).trim());
        includeBoats = Boolean.parseBoolean(p.getProperty("includeBoats", Boolean.toString(includeBoats)));
        showMessages = Boolean.parseBoolean(p.getProperty("showMessages", Boolean.toString(showMessages)));
        autorunOnLock = Boolean.parseBoolean(p.getProperty("autorunOnLock", Boolean.toString(autorunOnLock)));
        boatHoldTrack = Boolean.parseBoolean(p.getProperty("boatHoldTrack", Boolean.toString(boatHoldTrack)));
        LOG.info("Vehicle Auto-Run Compass Lock: enabled=" + enabled + " doubleTapMs=" + doubleTapMs
                + " includeBoats=" + includeBoats + " showMessages=" + showMessages + " autorunOnLock=" + autorunOnLock
                + " boatHoldTrack=" + boatHoldTrack);
    }

    @Override
    public boolean handleInput(String input, Boolean silent) {
        if (input == null) {
            return false;
        }
        String[] args = input.trim().split("\\s+");
        if (!args[0].equalsIgnoreCase("hlock")) {
            return false;
        }
        String cmd = args.length > 1 ? args[1].toLowerCase() : "status";
        switch (cmd) {
            case "on":
                enabled = true;
                System.out.println("[HeadingLock] enabled");
                break;
            case "off":
                enabled = false;
                System.out.println("[HeadingLock] disabled");
                break;
            case "lock":
                lockRequested = true;
                break;
            case "status":
                statusRequested = true;
                System.out.println("[HeadingLock] " + (enabled ? "enabled" : "disabled")
                        + (lock.isLocked() ? ", holding " + describe(lock.getTarget()) : ", not locked"));
                break;
            case "autorun":
                if (args.length > 2) {
                    autorunOnLock = args[2].equalsIgnoreCase("on") || args[2].equalsIgnoreCase("true");
                }
                System.out.println("[HeadingLock] autorun on lock is " + (autorunOnLock ? "on" : "off"));
                break;
            case "doubletap":
                if (args.length > 2) {
                    try {
                        doubleTapMs = Long.parseLong(args[2]);
                    } catch (NumberFormatException e) {
                        System.out.println("[HeadingLock] doubletap needs a number of milliseconds");
                        return true;
                    }
                }
                System.out.println("[HeadingLock] double-tap window is " + doubleTapMs + " ms");
                break;
            default:
                System.out.println("[HeadingLock] commands: hlock on | off | lock | status | autorun on|off | doubletap <ms>");
        }
        return true;
    }

    @Override
    public String getVersion() {
        return VERSION;
    }
}
