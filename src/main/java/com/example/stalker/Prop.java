package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;

/**
 * No ghost at all: waits for a moment when nobody is looking at the spot, then something is simply there.
 * Either near the player, or exactly where a watcher was standing.
 */
public class Prop extends Behavior {
    private final String forcedKind;   // "sign", "jukebox", or null = random from props.pool
    private final Location fixed;      // exact spot, or null = somewhere near the player
    private String kind;
    private int failures;

    Prop(StalkerPlugin plugin, Player target, String kind, Location fixed) {
        super(plugin, target);
        this.forcedKind = kind;
        this.fixed = fixed;
    }

    @Override
    boolean start() {
        kind = forcedKind != null ? forcedKind : plugin.props().randomKind();
        if (kind == null) {
            why = "No props enabled (props.pool in config.yml).";
            return false;
        }
        say("will leave a " + kind + (fixed != null ? " where the watcher stood" : " near you")
                + " the moment nobody is looking at the spot. Look away and wait.");
        return true;
    }

    private Location candidate() {
        var cfg = plugin.getConfig();
        var rnd = ThreadLocalRandom.current();
        double min = cfg.getDouble("props.min-distance", 6);
        double max = Math.max(min + 1, cfg.getDouble("props.max-distance", 14));
        double angle = rnd.nextDouble() * Math.PI * 2;
        double dist = min + rnd.nextDouble() * (max - min);
        Location probe = target.getLocation().add(Math.cos(angle) * dist, 0, Math.sin(angle) * dist);
        Location spot = Util.standable(probe);
        if (spot == null && !Util.isUnderground(target)) spot = Util.surface(probe);
        return spot;
    }

    @Override
    boolean tick() {
        if (ticks % 10 != 0) return false;   // check twice a second

        Location spot = fixed != null ? fixed : candidate();
        if (spot != null && Util.unseenByAll(spot)) {
            Location placed = plugin.props().place(kind, spot, target);
            if (placed != null) {
                say("left a " + kind + " " + Util.describe(target, placed) + ". It stays until /stalk cleanup.");
                return true;
            }
            if (fixed != null && ++failures > 5) {
                say("couldn't place anything at the watcher's spot. Skipped.");
                return true;
            }
        }
        if (ticks > 20 * plugin.getConfig().getInt("props.wait-seconds", 120)) {
            say("never got a moment when nobody was looking. Skipped.");
            return true;
        }
        return false;
    }
}
