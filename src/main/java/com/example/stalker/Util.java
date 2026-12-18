package com.example.stalker;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

public final class Util {
    private Util() {}

    /** Degrees between where the player is looking and a point in the world. */
    public static double angle(Player p, Location point) {
        Vector look = p.getEyeLocation().getDirection();
        Vector to = point.toVector().subtract(p.getEyeLocation().toVector());
        if (to.lengthSquared() < 1.0E-6) return 0;
        to.normalize();
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dot(to)))));
    }

    /** Nearest standable floor within a few blocks vertically (works in caves). Null if none / chunk not loaded. */
    public static Location standable(Location l) {
        World w = l.getWorld();
        if (w == null || !w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) return null;
        for (int dy = 3; dy >= -4; dy--) {
            Block b = w.getBlockAt(l.getBlockX(), l.getBlockY() + dy, l.getBlockZ());
            Block above = b.getRelative(0, 1, 0);
            if (b.getType().isSolid() && above.isPassable() && !above.isLiquid()
                    && b.getRelative(0, 2, 0).isPassable()) {
                return b.getLocation().add(0.5, 1, 0.5);
            }
        }
        return null;
    }

    /** True if a block sits between the player's eyes and this spot. */
    public static boolean hidden(Player p, Location spot) {
        Location eye = p.getEyeLocation();
        Vector dir = spot.clone().add(0, 1.6, 0).toVector().subtract(eye.toVector());
        double d = dir.length();
        if (d < 0.5) return false;
        return p.getWorld().rayTraceBlocks(eye, dir.normalize(), d, FluidCollisionMode.NEVER, true) != null;
    }

    /** A spot out of the player's sight, near `origin`, at least 6 blocks from the player. */
    public static Location findCover(Player p, Location origin, int r) {
        var rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 40; i++) {
            Location c = standable(origin.clone().add(rnd.nextInt(-r, r + 1), 0, rnd.nextInt(-r, r + 1)));
            if (c != null && c.getWorld() == p.getWorld() && hidden(p, c)
                    && c.distanceSquared(p.getLocation()) > 36) return c;
        }
        return null;
    }

    /** A standable spot roughly in front of the player. */
    public static Location spotAhead(Player p, double min, double max, double spreadDeg, boolean mustBeVisible) {
        var rnd = ThreadLocalRandom.current();
        Location pl = p.getLocation();
        for (int i = 0; i < 30; i++) {
            double yaw = Math.toRadians(pl.getYaw() + rnd.nextDouble(-spreadDeg, spreadDeg));
            Vector dir = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
            Location spot = standable(pl.clone().add(dir.multiply(min + rnd.nextDouble() * (max - min))));
            if (spot == null) continue;
            if (mustBeVisible && hidden(p, spot)) continue;
            return spot;
        }
        return null;
    }

    /** Ghost with its model, visible only to `target`. */
    public static Husk spawnGhost(StalkerPlugin plugin, Player target, Location loc) {
        Husk h = spawnBare(plugin, target, loc);
        Models.attach(plugin, h, target);
        return h;
    }

    /** Ghost without a model (used to test paths cheaply). */
    public static Husk spawnBare(StalkerPlugin plugin, Player target, Location loc) {
        Husk h = loc.getWorld().spawn(loc, Husk.class, e -> {
            e.setVisibleByDefault(false);      // nobody sees the real mob...
            e.setInvisible(true);              // ...and the model replaces its looks
            e.setSilent(true);
            e.setInvulnerable(true);
            e.setCollidable(false);            // lets it run through players
            e.setPersistent(false);
            e.setCanPickupItems(false);
            e.setAdult();
            var dmg = e.getAttribute(Attribute.ATTACK_DAMAGE);
            if (dmg != null) dmg.setBaseValue(0);
            e.getPersistentDataContainer().set(plugin.ghostKey, PersistentDataType.BYTE, (byte) 1);
        });
        Bukkit.getMobGoals().removeAllGoals(h);   // no AI, we drive it ourselves
        target.showEntity(plugin, h);
        return h;
    }
}
