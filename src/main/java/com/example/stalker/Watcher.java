package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Appears far away, barely visible. Vanishes when the screen leaves it, or when it's looked at directly. */
public class Watcher extends Behavior {
    boolean spotted;
    Location lastLoc;
    private int seen;

    Watcher(StalkerPlugin plugin, Player target) { super(plugin, target); }

    @Override
    boolean start() {
        var cfg = plugin.getConfig();
        Location spot = Util.spotAhead(target,
                cfg.getDouble("watcher.min-distance", 16), cfg.getDouble("watcher.max-distance", 34), 40, true);
        if (spot == null) {
            why = "Couldn't find open ground you could see, even close up. Try somewhere more open.";
            return false;
        }
        lastLoc = spot;
        mob = spawnGhost(spot);
        say("standing " + Util.describe(target, spot) + ". Look straight at it for half a second to make it vanish; look away and it vanishes too.");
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
                say("spotted. Gone.");
                return true;
            }
        } else {
            seen = 0;
        }

        if (ticks > 40 && angle > 55) {
            say("you looked away. Gone.");
            return true;
        }
        if (ticks > 20 * plugin.getConfig().getInt("watcher.give-up-seconds", 25)) {
            say("never noticed. Gone.");
            return true;
        }
        return false;
    }
}
