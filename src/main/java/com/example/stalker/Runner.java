package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Starts out of sight (behind blocks if there are any), sprints at the player and runs straight through them.
 * Works anywhere there's floor to run on; spawn points come from the real walkable floor, so they're reachable.
 */
public class Runner extends Behavior {
    private Location through;
    private Location playerStart;
    private List<Walk.Node> nodes;
    private boolean passing;
    private boolean moved;
    private int passTicks;
    private int pathFails;
    private double speed;
    private final List<Location> fallbacks = new ArrayList<>();

    Runner(StalkerPlugin plugin, Player target) { super(plugin, target); }

    private record Cand(Walk.Node node, int score) {}

    @Override
    boolean start() {
        var cfg = plugin.getConfig();
        speed = cfg.getDouble("runner.speed", 2.0);
        playerStart = target.getLocation();
        Location here = Util.standable(playerStart);
        if (here == null) {
            why = "No solid ground under that player (flying, swimming or in a tiny gap?).";
            return false;
        }

        nodes = Walk.reachable(here, cfg.getInt("runner.max-path", 24), 2500);
        int minPath = cfg.getInt("runner.min-path", 10);
        Collections.shuffle(nodes);

        // score: 3 = hidden and ahead of the player, 2 = hidden, 1 = out of their view cone. Anything they'd see is skipped.
        List<Cand> cands = new ArrayList<>();
        int looked = 0;
        for (Walk.Node n : nodes) {
            if (n.steps() < minPath || n.loc().distanceSquared(playerStart) < 64) continue;
            if (++looked > 300) break;
            boolean hid = Util.hidden(target, n.loc());
            boolean ahead = Util.angle(target, n.loc().clone().add(0, 1, 0)) < 80;
            int score = hid ? (ahead ? 3 : 2) : (!ahead ? 1 : 0);
            if (score > 0) cands.add(new Cand(n, score));
        }
        cands.sort((a, b) -> b.score() - a.score());

        if (cands.isEmpty()) {
            why = nodes.size() < 15
                    ? "Not enough open floor around that player to run on (needs a space ~10+ blocks long)."
                    : "Found floor, but every spot to start from is in the player's view. Try again in a moment.";
            return false;
        }

        // The real ghost starts at the best spot. The next few are backups in case the game can't path from it.
        Cand best = cands.get(0);
        for (int i = 1; i < Math.min(6, cands.size()); i++) fallbacks.add(cands.get(i).node().loc());

        mob = Util.spawnBare(plugin, target, best.node().loc());
        if (!Models.attach(plugin, mob, target)) say("The model did NOT attach, so the ghost is invisible. See the console.");
        Models.play(mob, plugin.runAnim());
        announce();
        through = pickThrough(nodes, playerStart, best.node().loc());
        say("starts " + Util.describe(target, best.node().loc())
                + (best.score() >= 2 ? ", hidden from you" : ", out of your view") + ". Listen for footsteps.");
        return true;
    }

    /** A spot a few blocks beyond the player, on the far side from where the ghost starts. */
    private Location pickThrough(List<Walk.Node> nodes, Location pl, Location from) {
        Vector approach = pl.toVector().subtract(from.toVector()).setY(0);
        if (approach.lengthSquared() < 0.01) return null;
        approach.normalize();
        Location best = null;
        double bestDot = 0.5;
        for (Walk.Node n : nodes) {
            double d = n.loc().distance(pl);
            if (d < 5 || d > 10) continue;
            Vector v = n.loc().toVector().subtract(pl.toVector()).setY(0);
            if (v.lengthSquared() < 0.01) continue;
            double dot = v.normalize().dot(approach);
            if (dot > bestDot) {
                bestDot = dot;
                best = n.loc();
            }
        }
        return best;
    }

    @Override
    boolean tick() {
        Location pl = target.getLocation();
        Location ml = mob.getLocation();
        double d = ml.distance(pl);

        if (ticks % 5 == 0) footstep(ml);

        if (!passing && d < 2.5) {
            passing = true;
            say("reached you.");
            if (through != null) mob.getPathfinder().moveTo(through, speed);
        }
        if (passing) {
            if (through == null) return ++passTicks > 10;   // nowhere to run on to: just fade after a moment
            if (d > 7) return true;                         // it passed through, gone
        }

        if (!moved) {
            // A mob can't path until it's standing on the ground, which isn't true the tick it spawns. Retry a few times.
            if (ticks >= 3 && ticks % 4 == 3) {
                moved = mob.getPathfinder().moveTo(passing && through != null ? through : pl, speed);
                if (!moved && ++pathFails >= 3) {
                    if (fallbacks.isEmpty()) {
                        say("couldn't find a path to you from any starting spot.");
                        return true;
                    }
                    Location next = fallbacks.remove(0);
                    mob.teleport(next);
                    through = pickThrough(nodes, playerStart, next);
                    pathFails = 0;
                    say("no path from there, trying another spot.");
                }
            }
        } else if (ticks % 10 == 1) {
            // Re-path twice a second at most. Re-issuing every few ticks resets the path and makes it stutter.
            mob.getPathfinder().moveTo(passing ? through : pl, speed);
        }

        if (ticks > 20 * 12) {
            say("timed out.");
            return true;
        }
        return false;
    }

    private void footstep(Location ml) {
        Block floor = ml.clone().subtract(0, 0.5, 0).getBlock();
        Sound s = floor.getType().isAir() ? Sound.BLOCK_STONE_STEP : floor.getBlockData().getSoundGroup().getStepSound();
        target.playSound(ml, s, 0.8f, 1f);
    }
}
