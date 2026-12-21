package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.entity.Husk;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.UUID;

public abstract class Behavior {
    protected final StalkerPlugin plugin;
    protected final Player target;
    protected Husk mob;
    protected TextDisplay nameTag;
    protected int ticks;
    private boolean announced;

    /** Who ran /stalk trigger. They get progress messages for this run. */
    protected UUID observer;
    /** Shown to the admin when start() returns false. */
    protected String why = "Conditions weren't right. Try again or move somewhere else.";

    Behavior(StalkerPlugin plugin, Player target) {
        this.plugin = plugin;
        this.target = target;
    }

    /** false = conditions not met (set `why`). */
    abstract boolean start();

    /** called every tick. true = finished. */
    abstract boolean tick();

    String why() { return why; }

    boolean lost() {
        return mob != null && (mob.isDead() || !mob.isValid() || mob.getWorld() != target.getWorld());
    }

    /** Message to the admin who triggered this and to anyone in /stalk debug. Silent in normal use. */
    protected void say(String msg) {
        plugin.debugSay(getClass().getSimpleName() + ": " + msg, observer);
    }

    /** Spawns the ghost and tells the admin if the model failed to attach (that's an invisible ghost). */
    protected Husk spawnGhost(Location loc) {
        Husk h = Util.spawnGhost(plugin, target, loc);
        nameTag = Util.spawnNametag(plugin, target, loc);
        announce();
        if (!Models.has(h)) say("The model did NOT attach, so the ghost is invisible. See the console for the reason.");
        return h;
    }

    /** "[UUID_MISSING] joined the game" + tab entry, for the target only. Once per behavior. */
    protected void announce() {
        if (announced) return;
        announced = true;
        FakePlayer.join(plugin, target);
    }

    /** Moves the ghost and its name tag together. */
    protected void place(Location l) {
        l = l.clone();
        l.setYaw(l.getYaw() + (float) plugin.getConfig().getDouble("ghost.yaw-offset", 0));
        mob.teleport(l);
        mob.setBodyYaw(l.getYaw());   // a mob moved by hand doesn't turn its body on its own
        if (nameTag != null) nameTag.teleport(l.clone().add(0, plugin.getConfig().getDouble("ghost.nametag-height", 2.3), 0));
    }

    /**
     * Turns a standing ghost to face the target. Goes through place(), so the model-orientation correction
     * (ghost.yaw-offset, /stalk yaw) applies, and the body turns with it.
     */
    protected void faceTarget() {
        Location l = mob.getLocation();
        Vector v = target.getLocation().toVector().subtract(l.toVector()).setY(0);
        if (v.lengthSquared() < 1.0E-4) return;
        l.setDirection(v);
        place(l);
    }

    void cleanup() {
        if (nameTag != null) {
            nameTag.remove();
            nameTag = null;
        }
        if (mob != null) {
            Models.forget(mob);
            mob.remove();
        }
        if (announced) {
            announced = false;
            FakePlayer.leave(plugin, target);
        }
    }
}
