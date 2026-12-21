package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/** Appears far away, barely visible. Vanishes when the screen leaves it, or when it's looked at directly. */
public class Watcher extends Behavior {
    boolean spotted;
    Location lastLoc;
    private int seen;

    Watcher(StalkerPlugin plugin, Player target) { super(plugin, target); }

    @Override
    boolean start() {
        var cfg = plugin.getConfig();
        double min = cfg.getDouble("watcher.min-distance", 16);
        double max = cfg.getDouble("watcher.max-distance", 34);
        Location spot = Util.peekSpot(target, min, max, 40);   // beside a block, only part of it showing
        boolean peeking = spot != null;
        if (spot == null) spot = Util.spotAhead(target, min, max, 40, true);
        if (spot == null) {
            why = "Couldn't find open ground you could see, even close up. Try somewhere more open.";
            return false;
        }
        lastLoc = spot;
        mob = spawnGhost(spot);
        faceTarget();
        Models.play(mob, plugin.getConfig().getString("animations.watch", plugin.idleAnim()));
        say("standing " + Util.describe(target, spot)
                + (peeking ? ", peeking out from behind a block" : ", in the open (nothing nearby to hide behind)")
                + ". Put your crosshair on it and it vanishes with a sound; look away and it vanishes silently.");
        return true;
    }

    @Override
    boolean tick() {
        lastLoc = mob.getLocation();
        if (ticks % 4 == 0) faceTarget();
        // a quiet sound now and then while it stands there
        if (ticks % 25 == 0 && ThreadLocalRandom.current().nextDouble() < plugin.getConfig().getDouble("sounds.watching.chance", 0.3)) {
            Sfx.watching(plugin, target);
        }
        double tooClose = plugin.getConfig().getDouble("watcher.vanish-distance", 8);
        if (ticks > 10 && mob.getLocation().distanceSquared(target.getLocation()) < tooClose * tooClose) {
            spotted = true;   // counts as noticed, so something may still get left where it stood
            say("you walked up to it. Gone.");
            return true;
        }
        double angle = Util.angle(target, mob.getLocation().add(0, 1, 0));

        // "Spotted" = the crosshair is on it (a few ticks so a quick sweep across it doesn't count).
        if (Util.crosshairOn(target, mob, plugin.getConfig().getDouble("watcher.hover-leniency", 0.4))) {
            if (++seen >= plugin.getConfig().getInt("watcher.hover-ticks", 3)) {
                spotted = true;
                Sfx.spotted(plugin, target, mob.getEyeLocation());
                say("crosshair on it. Gone.");
                return true;
            }
        } else {
            seen = 0;
        }

        if (ticks > 40 && angle > 55) {
            say("you looked away. Gone.");
            return true;
        }
        if (ticks > 20 * plugin.getConfig().getInt("watcher.give-up-seconds", 60)) {
            say("never noticed. Gone.");
            return true;
        }
        return false;
    }
}
