package com.example.stalker;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.UUID;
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

    /** Ground level at x/z regardless of height (for far away outdoor spots on hills). */
    public static Location surface(Location l) {
        World w = l.getWorld();
        if (w == null || !w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)) return null;
        Block top = w.getHighestBlockAt(l.getBlockX(), l.getBlockZ(), HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Block above = top.getRelative(0, 1, 0);
        if (top.getType().isSolid() && above.isPassable() && !above.isLiquid()
                && above.getRelative(0, 1, 0).isPassable()) {
            return top.getLocation().add(0.5, 1, 0.5);
        }
        return null;
    }

    public static boolean isUnderground(Player p) {
        Location l = p.getLocation();
        return l.getBlock().getLightFromSky() <= 2 && l.getY() < l.getWorld().getHighestBlockYAt(l) - 2;
    }

    /** True if a block sits between the player's eyes and this spot. */
    public static boolean hidden(Player p, Location spot) {
        Location eye = p.getEyeLocation();
        Vector dir = spot.clone().add(0, 1.6, 0).toVector().subtract(eye.toVector());
        double d = dir.length();
        if (d < 0.5) return false;
        return p.getWorld().rayTraceBlocks(eye, dir.normalize(), d, FluidCollisionMode.NEVER, true) != null;
    }

    /** True if no nearby player could currently see this spot. */
    public static boolean unseenByAll(Location spot) {
        for (Player p : spot.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(spot) > 64 * 64) continue;
            if (angle(p, spot.clone().add(0, 0.5, 0)) < 75 && !hidden(p, spot)) return false;
        }
        return true;
    }

    /**
     * A standable spot roughly in front of the player. If nothing fits it relaxes on its own:
     * comes closer (down to ~10 blocks) and looks in a wider arc, so it works in forests and hills too.
     */
    public static Location spotAhead(Player p, double min, double max, double spreadDeg, boolean mustBeVisible) {
        var rnd = ThreadLocalRandom.current();
        Location pl = p.getLocation();
        boolean outdoors = !isUnderground(p);
        double floor = Math.min(10, max);
        for (int i = 0; i < 60; i++) {
            double t = i / 59.0;
            double hi = max - t * (max - floor);
            double lo = Math.min(min, hi);
            double spread = spreadDeg + t * (100 - spreadDeg);
            double yaw = Math.toRadians(pl.getYaw() + rnd.nextDouble(-spread, spread));
            Vector dir = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
            Location probe = pl.clone().add(dir.multiply(lo + rnd.nextDouble() * (hi - lo)));
            Location spot = standable(probe);
            if (spot == null && outdoors) spot = surface(probe);
            if (spot == null) continue;
            if (mustBeVisible && hidden(p, spot)) continue;
            return spot;
        }
        return null;
    }

    /** "28 blocks away, ahead left, below you (x y z)". For test messages. */
    public static String describe(Player p, Location loc) {
        Location pl = p.getLocation();
        double dist = loc.getWorld() == pl.getWorld() ? loc.distance(pl) : -1;
        double yawTo = Math.toDegrees(Math.atan2(-(loc.getX() - pl.getX()), loc.getZ() - pl.getZ()));
        double rel = ((yawTo - pl.getYaw()) % 360 + 540) % 360 - 180;   // positive = to the player's right
        double a = Math.abs(rel);
        String side = rel > 0 ? "right" : "left";
        String dir = a < 25 ? "straight ahead"
                : a < 70 ? "ahead " + side
                : a < 110 ? "to your " + side
                : a < 155 ? "behind " + side
                : "directly behind you";
        double dy = loc.getY() - pl.getY();
        String vert = dy > 3 ? ", above you" : dy < -3 ? ", below you" : "";
        return String.format("%d blocks away, %s%s (%d %d %d)",
                Math.round(dist), dir, vert, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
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
        if (plugin.debugging()) {                 // test mode: outline it and let the admins see it too
            h.setGlowing(true);
            for (UUID id : plugin.debugAdmins()) {
                Player admin = Bukkit.getPlayer(id);
                if (admin != null) admin.showEntity(plugin, h);
            }
        }
        return h;
    }
}
