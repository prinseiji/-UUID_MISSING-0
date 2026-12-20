package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Husk;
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
    private boolean passing;
    private int passTicks;
    private double speed;

    Runner(StalkerPlugin plugin, Player target) { super(plugin, target); }

    private record Cand(Walk.Node node, int score) {}

    @Override
    boolean start() {
        var cfg = plugin.getConfig();
        speed = cfg.getDouble("runner.speed", 2.0);
        Location pl = target.getLocation();
        Location here = Util.standable(pl);
        if (here == null) {
            why = "No solid ground under that player (flying, swimming or in a tiny gap?).";
            return false;
        }

        List<Walk.Node> nodes = Walk.reachable(here, cfg.getInt("runner.max-path", 24), 2500);
        int minPath = cfg.getInt("runner.min-path", 10);
        Collections.shuffle(nodes);

        // score: 3 = hidden and ahead of the player, 2 = hidden, 1 = out of their view cone. Anything they'd see is skipped.
        List<Cand> cands = new ArrayList<>();
        int looked = 0;
        for (Walk.Node n : nodes) {
            if (n.steps() < minPath || n.loc().distanceSquared(pl) < 64) continue;
            if (++looked > 300) break;
            boolean hid = Util.hidden(target, n.loc());
            boolean ahead = Util.angle(target, n.loc().clone().add(0, 1, 0)) < 80;
            int score = hid ? (ahead ? 3 : 2) : (!ahead ? 1 : 0);
            if (score > 0) cands.add(new Cand(n, score));
        }
        cands.sort((a, b) -> b.score() - a.score());

        for (Cand c : cands.subList(0, Math.min(6, cands.size()))) {
            Husk test = Util.spawnBare(plugin, target, c.node().loc());   // path test without a model
            if (test.getPathfinder().findPath(pl) == null) {
                test.remove();
                continue;
            }
            mob = test;
            if (!Models.attach(plugin, mob, target)) say("The model did NOT attach, so the ghost is invisible. See the console.");
            Models.play(mob, plugin.runAnim());
            through = pickThrough(nodes, pl, c.node().loc());
            say("starts " + Util.describe(target, c.node().loc())
                    + (c.score() >= 2 ? ", hidden from you" : ", out of your view") + ". Listen for footsteps.");
            return true;
        }

        why = nodes.size() < 15
                ? "Not enough open floor around that player to run on (needs a space ~10+ blocks long)."
                : "Found floor, but nowhere out of the player's sight with a path to them. Try again in a moment.";
        return false;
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
        }

        if (passing) {
            if (through == null) return ++passTicks > 10;   // nowhere to run on to: just fade after a moment
            if (d > 7) return true;                         // it passed through, gone
        }

        // Re-path twice a second at most. Re-issuing every few ticks resets the path and makes it stutter.
        if (ticks % 10 == 1) mob.getPathfinder().moveTo(passing ? through : pl, speed);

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
