package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/** Ambush in caves: starts hidden behind blocks ahead, sprints at the player and runs straight through. */
public class CaveRunner extends Behavior {
    private boolean passing;

    CaveRunner(StalkerPlugin plugin, Player target) { super(plugin, target); }

    @Override
    boolean start() {
        Location pl = target.getLocation();
        boolean underground = pl.getBlock().getLightFromSky() == 0
                && pl.getY() < pl.getWorld().getHighestBlockYAt(pl) - 4;
        if (!underground) {
            why = "That player isn't underground (needs to be in a cave or mine).";
            return false;
        }

        var rnd = ThreadLocalRandom.current();
        for (int i = 0; i < 30; i++) {
            double yaw = Math.toRadians(pl.getYaw() + rnd.nextDouble(-50, 50));
            Vector dir = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
            Location spot = Util.standable(pl.clone().add(dir.multiply(14 + rnd.nextDouble(10))));
            if (spot == null || !Util.hidden(target, spot)) continue;   // must be behind blocks / a corner

            Husk test = Util.spawnBare(plugin, target, spot);            // cheap path test, no model yet
            if (test.getPathfinder().findPath(pl) != null) {
                mob = test;
                Models.attach(plugin, mob, target);
                Models.play(mob, plugin.runAnim());
                return true;
            }
            test.remove();
        }
        why = "Couldn't find a hidden spot with a walkable path to the player (open caves work best).";
        return false;
    }

    @Override
    boolean tick() {
        Location pl = target.getLocation();
        Location ml = mob.getLocation();
        double d = ml.distance(pl);

        if (ticks % 4 == 0) {   // footsteps matching the floor material, heard only by the target
            target.playSound(ml, ml.clone().subtract(0, 1, 0).getBlock()
                    .getBlockData().getSoundGroup().getStepSound(), 0.8f, 1f);
        }

        if (ticks % 5 == 0) {   // aim past the player so it runs straight through them
            Vector dir = pl.toVector().subtract(ml.toVector()).setY(0);
            if (dir.lengthSquared() > 0.01) {
                dir.normalize();
                Location through = Util.standable(pl.clone().add(dir.multiply(8)));
                mob.getPathfinder().moveTo(through != null ? through : pl, 2.2);
            }
        }

        if (d < 1.5) passing = true;
        if (passing && d > 6) return true;   // it passed through, gone
        return ticks > 20 * 8;
    }
}
