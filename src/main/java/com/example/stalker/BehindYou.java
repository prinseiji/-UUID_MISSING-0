package com.example.stalker;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Appears out of sight close behind the player, then stays behind them, staring at their back.
 * If they turn around and see it, or back into it, it vanishes with the sound.
 * "trail" mode follows where they've walked; "look" mode keeps re-aiming to whatever is behind them right now.
 * In "hit" mode it also punches them once first.
 */
public class BehindYou extends Behavior {
    private Location pos;                                    // exact position, driven by us
    private final ArrayDeque<Vector> trail = new ArrayDeque<>();   // where the player has been, newest first
    private double step;                                     // max blocks per tick
    private double dist;                                     // how far behind it stays
    private double seeAngle;
    private double touch;
    private int seeNeeded;
    private boolean lookMode;
    private boolean hits;
    private boolean struck;
    private int hitAt = -1;
    private int seenTicks;

    BehindYou(StalkerPlugin plugin, Player target) { super(plugin, target); }

    @Override
    boolean start() {
        var cfg = plugin.getConfig();
        var rnd = ThreadLocalRandom.current();
        step = cfg.getDouble("behind.blocks-per-second", 8) / 20.0;
        dist = Math.max(2, cfg.getDouble("behind.distance", 3));
        seeAngle = cfg.getDouble("behind.see-angle", 60);
        seeNeeded = Math.max(1, cfg.getInt("behind.see-ticks", 8));
        touch = cfg.getDouble("behind.touch-distance", 0.8);

        String follow = cfg.getString("behind.follow", "random").toLowerCase(Locale.ROOT);
        lookMode = follow.equals("look") || (follow.equals("random") && rnd.nextBoolean());

        String mode = cfg.getString("behind.mode", "vanish").toLowerCase(Locale.ROOT);
        hits = mode.equals("hit") || (mode.equals("random") && rnd.nextDouble() < cfg.getDouble("behind.hit-chance", 0.35));

        double spawnMin = cfg.getDouble("behind.spawn-distance-min", 3);
        double spawnMax = Math.max(spawnMin, cfg.getDouble("behind.spawn-distance-max", 6));
        Location spot = spotBehind(spawnMin, spawnMax);
        if (spot == null) {
            why = "No open floor behind that player (a wall or a drop right behind them?).";
            return false;
        }
        pos = spot.clone();
        mob = spawnGhost(pos);
        mob.setAI(false);          // we move it ourselves
        mob.setGravity(false);
        faceTarget();
        say("appeared " + Util.describe(target, pos) + ". It "
                + (lookMode ? "stays directly behind wherever you look" : "follows your trail about " + (int) dist + " blocks back")
                + ". Turn around to see it vanish" + (hits ? ". This one will also hit you once first." : "."));
        return true;
    }

    /** A standable spot behind the player where they can't see it. Tries closer if the first spots don't work. */
    private Location spotBehind(double min, double max) {
        var rnd = ThreadLocalRandom.current();
        Location pl = target.getLocation();
        for (int i = 0; i < 40; i++) {
            double d = min + rnd.nextDouble() * (max - min) * (1 - i / 60.0);
            double yaw = Math.toRadians(pl.getYaw() + 180 + rnd.nextDouble(-45, 45));
            Vector dir = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
            Location spot = Util.standable(pl.clone().add(dir.multiply(d)));
            if (spot != null && Util.angle(target, spot.clone().add(0, 1, 0)) > 100) return spot;
        }
        return null;
    }

    @Override
    boolean tick() {
        var cfg = plugin.getConfig();
        Location pl = target.getLocation();
        recordTrail(pl);

        // They backed into it.
        if (pos.distanceSquared(pl) < touch * touch) {
            Sfx.spotted(plugin, target, mob.getEyeLocation());
            say("you walked into it. Gone.");
            return true;
        }

        // They turned around and can see it. Has to hold for a moment, so a flick past doesn't count.
        boolean inView = Util.angle(target, pos.clone().add(0, 1, 0)) < seeAngle && Util.visibleSamples(target, pos) > 0;
        if (inView) {
            if (++seenTicks >= seeNeeded) {
                Sfx.spotted(plugin, target, mob.getEyeLocation());
                say("you turned around and saw it. Gone.");
                return true;
            }
        } else {
            seenTicks = 0;
        }

        // Hit mode: once it has caught up, it waits a few seconds, then strikes once.
        if (hits && !struck) {
            if (hitAt < 0 && pos.distance(pl) <= dist + 1) {
                int min = cfg.getInt("behind.hit-delay-min-seconds", 4);
                int max = Math.max(min, cfg.getInt("behind.hit-delay-max-seconds", 10));
                hitAt = ticks + 20 * (min + ThreadLocalRandom.current().nextInt(max - min + 1));
            }
            if (hitAt >= 0 && ticks >= hitAt) strike(pl);
        }

        follow(pl);

        if (ticks > 20 * cfg.getInt("behind.give-up-seconds", 45)) {
            say("you never turned around. Gone.");
            return true;
        }
        return false;
    }

    private void recordTrail(Location pl) {
        Vector now = pl.toVector();
        if (trail.isEmpty() || trail.peekFirst().distanceSquared(now) >= 0.16) {   // a point every 0.4 blocks
            trail.addFirst(now);
            if (trail.size() > 60) trail.pollLast();
        }
    }

    /** Where it wants to be. */
    private Location goal(Location pl) {
        if (lookMode) {
            // Directly behind wherever they're looking right now. Spin fast enough and you catch it.
            Vector back = pl.getDirection().setY(0);
            if (back.lengthSquared() > 1.0E-4) {
                back.normalize().multiply(-dist);
                Location g = Util.standable(pl.clone().add(back));
                return g != null ? g : pos;
            }
        } else {
            // On the player's trail, `dist` blocks of walking behind them.
            double walked = 0;
            Vector prev = pl.toVector();
            for (Vector p : trail) {   // newest first
                walked += prev.distance(p);
                prev = p;
                if (walked >= dist) {
                    Location g = new Location(pl.getWorld(), p.getX(), p.getY(), p.getZ());
                    Location floor = Util.standable(g);
                    return floor != null ? floor : g;
                }
            }
        }
        // They've barely moved (or are looking straight up/down): close in along the line it's already on.
        Vector away = pos.toVector().subtract(pl.toVector()).setY(0);
        if (away.lengthSquared() < 0.01) away = new Vector(0, 0, 1);
        away.normalize().multiply(dist);
        Location g = Util.standable(pl.clone().add(away));
        return g != null ? g : pos;
    }

    private void follow(Location pl) {
        Location goal = goal(pl);
        Vector to = goal.toVector().subtract(pos.toVector());
        double len = to.length();
        double moved = 0;
        if (len > 0.15) {
            moved = Math.min(step * plugin.speedFactor(), len);
            pos.add(to.multiply(moved / len));
        }
        Models.play(mob, moved <= 0 ? plugin.idleAnim()
                : moved * 20 / plugin.speedFactor() > 5.0 ? plugin.runAnim()
                : plugin.getConfig().getString("animations.walk", plugin.idleAnim()));

        if (moved > 0 || ticks % 4 == 0) {   // keep staring at them even while standing still
            Location l = pos.clone();
            Vector look = pl.toVector().subtract(pos.toVector()).setY(0);
            if (look.lengthSquared() > 1.0E-4) l.setDirection(look);
            place(l);
        }
    }

    /** Steps right up behind them and punches once. Never takes the last heart. */
    private void strike(Location pl) {
        struck = true;
        Vector back = pos.toVector().subtract(pl.toVector()).setY(0);
        if (back.lengthSquared() > 0.01) {
            Location close = Util.standable(pl.clone().add(back.normalize().multiply(1.2)));
            if (close != null) pos = close;
        }
        Location l = pos.clone();
        Vector look = pl.toVector().subtract(pos.toVector()).setY(0);
        if (look.lengthSquared() > 1.0E-4) l.setDirection(look);
        place(l);

        String attack = plugin.getConfig().getString("animations.attack", "");
        if (!attack.isEmpty()) Models.play(mob, attack);

        GameMode gm = target.getGameMode();
        double dmg = Math.min(plugin.getConfig().getDouble("behind.hit-damage", 1.0), target.getHealth() - 1);
        if (dmg > 0 && gm != GameMode.CREATIVE && gm != GameMode.SPECTATOR) {
            plugin.allowHit(mob.getUniqueId());
            try {
                target.damage(dmg, mob);
            } finally {
                plugin.clearHit(mob.getUniqueId());
            }
        }
        say("hit you once (" + dmg + " damage). Turn around.");
    }
}
