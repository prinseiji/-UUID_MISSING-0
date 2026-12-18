package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Appears far away in fog, barely visible. Vanishes when the screen leaves it. Spotted = fog clears. */
public class Watcher extends Behavior {
    boolean spotted;
    Location lastLoc;
    private int seen;

    Watcher(StalkerPlugin plugin, Player target) { super(plugin, target); }

    @Override
    boolean start() {
        var cfg = plugin.getConfig();
        Location spot = Util.spotAhead(target,
                cfg.getDouble("watcher.min-distance", 34), cfg.getDouble("watcher.max-distance", 42), 30, true);
        if (spot == null) {
            why = "No open line of sight ~40 blocks ahead of that player (trees, hills and caves block it).";
            return false;
        }
        lastLoc = spot;
        mob = Util.spawnGhost(plugin, target, spot);
        fogOn();
        return true;
    }

    @Override
    boolean tick() {
        lastLoc = mob.getLocation();
        mob.lookAt(target);
        double angle = Util.angle(target, mob.getLocation().add(0, 1, 0));
        boolean los = target.hasLineOfSight(mob);

        if (angle < 8 && los) {
            if (++seen > 10) {          // looked straight at it for ~0.5s
                spotted = true;
                fogOff();
                return true;
            }
        } else {
            seen = 0;
        }

        if (ticks > 40 && angle > 55) return true;   // screen left it, gone
        return ticks > 20 * plugin.getConfig().getInt("watcher.give-up-seconds", 25);
    }
}
