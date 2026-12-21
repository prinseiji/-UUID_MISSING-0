package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Starts out of sight (behind blocks if there are any), sprints at the player and runs straight through them.
 *
 * It does not use the game's mob pathfinding or physics. It follows a route over floor it knows is walkable
 * and is moved along it at a fixed speed, so it can't get stuck in holes, wait on a collision, or give up.
 */
public class Runner extends Behavior {
    private Location root;                       // where the player stood when the route was planned
    private List<Walk.Node> nodes;
    private final ArrayDeque<Location> route = new ArrayDeque<>();
    private Location pos;                        // where the ghost is, exactly
    private double step;                         // blocks per tick
    private boolean passing;
    private int endTicks;

    Runner(StalkerPlugin plugin, Player target) { super(plugin, target); }

    private record Cand(Walk.Node node, int score) {}

    @Override
    boolean start() {
        var cfg = plugin.getConfig();
        step = cfg.getDouble("runner.blocks-per-second", 12) / 20.0;
        int minPath = cfg.getInt("runner.min-path", 8);
        int maxPath = Math.max(minPath, cfg.getInt("runner.max-path", 18));

        Location here = Util.standable(target.getLocation());
        if (here == null) {
            why = "No solid ground under that player (flying, swimming or in a tiny gap?).";
            return false;
        }
        root = here;
        nodes = Walk.reachable(here, maxPath + 8, 2500);
        Collections.shuffle(nodes);

        // score: 3 = hidden and ahead of the player, 2 = hidden, 1 = out of their view cone. Anything they'd see is skipped.
        Cand best = null;
        int looked = 0;
        for (Walk.Node n : nodes) {
            if (n.steps() < minPath || n.steps() > maxPath || n.loc().distanceSquared(here) < 36) continue;
            if (++looked > 300) break;
            boolean hid = Util.hidden(target, n.loc());
            boolean ahead = Util.angle(target, n.loc().clone().add(0, 1, 0)) < 80;
            int score = hid ? (ahead ? 3 : 2) : (!ahead ? 1 : 0);
            if (score > 0 && (best == null || score > best.score())) best = new Cand(n, score);
            if (best != null && best.score() == 3) break;
        }
        if (best == null) {
            why = nodes.size() < 15
                    ? "Not enough open floor around that player to run on (needs a space ~10+ blocks long)."
                    : "Found floor, but every spot to start from is in the player's view. Try again in a moment.";
            return false;
        }

        pos = best.node().loc().clone();
        mob = Util.spawnBare(plugin, target, pos);
        mob.setAI(false);          // we move it ourselves
        mob.setGravity(false);
        nameTag = Util.spawnNametag(plugin, target, pos);
        if (!Models.attach(plugin, mob, target)) say("The model did NOT attach, so the ghost is invisible. See the console.");
        Models.play(mob, plugin.runAnim());
        announce();

        plan(best.node(), here);
        say("starts " + Util.describe(target, pos) + (best.score() >= 2 ? ", hidden from you" : ", out of your view")
                + ", running " + Math.round(step * 20) + " blocks/second. Listen for footsteps.");
        return true;
    }

    /** Route: from `from` to where the player stands, then on past them to a spot on the far side. */
    private void plan(Walk.Node from, Location playerCell) {
        route.clear();
        List<Location> toPlayer = Walk.chain(from);                       // from ... player's cell
        route.addAll(toPlayer.subList(1, toPlayer.size()));               // we already stand on the first one

        Walk.Node through = pickThrough(nodes, playerCell, from.loc());
        if (through != null) {
            List<Location> out = Walk.chain(through);                     // through ... player's cell
            Collections.reverse(out);                                     // player's cell ... through
            route.addAll(out.subList(1, out.size()));
        }
    }

    /** A spot 5-10 blocks beyond the player, on the far side from where the ghost starts. */
    private Walk.Node pickThrough(List<Walk.Node> nodes, Location pl, Location from) {
        Vector approach = pl.toVector().subtract(from.toVector()).setY(0);
        if (approach.lengthSquared() < 0.01) return null;
        approach.normalize();
        Walk.Node best = null;
        double bestDot = 0.5;
        for (Walk.Node n : nodes) {
            double d = n.loc().distance(pl);
            if (d < 5 || d > 10) continue;
            Vector v = n.loc().toVector().subtract(pl.toVector()).setY(0);
            if (v.lengthSquared() < 0.01) continue;
            double dot = v.normalize().dot(approach);
            if (dot > bestDot) {
                bestDot = dot;
                best = n;
            }
        }
        return best;
    }

    /** The player walked off: plan again from where the ghost is now. */
    private void replan(Location pl) {
        Location here = Util.standable(pl);
        if (here == null) return;
        List<Walk.Node> fresh = Walk.reachable(here, 30, 2500);
        Walk.Node mine = null;
        double closest = 9;   // must be within 3 blocks of where the ghost is
        for (Walk.Node n : fresh) {
            double d = n.loc().distanceSquared(pos);
            if (d < closest) {
                closest = d;
                mine = n;
            }
        }
        if (mine == null) return;   // too far from the new floor map: keep the old plan
        nodes = fresh;
        root = here;
        plan(mine, here);
    }

    @Override
    boolean tick() {
        Location pl = target.getLocation();
        if (ticks % 5 == 0) footstep(pos);

        if (!passing && pos.distanceSquared(pl) < 6.25) {
            passing = true;
            say("reached you.");
        }
        if (!passing && ticks % 10 == 0 && pl.distanceSquared(root) > 9) replan(pl);

        advance();

        // Gone shortly after it has passed through you: not before it reaches you, not after it runs on.
        if (passing && pos.distanceSquared(pl) > sq(plugin.getConfig().getDouble("runner.vanish-distance", 4))) {
            say("passed through you. Gone.");
            return true;
        }

        if (route.isEmpty()) return ++endTicks > 6;   // ran out of floor: gone a moment later
        if (ticks > 20 * 10 / plugin.speedFactor()) {
            say("timed out.");
            return true;
        }
        return false;
    }

    private static double sq(double v) { return v * v; }

    /** Moves the ghost `step` blocks along the route, facing the way it's going. */
    private void advance() {
        double left = step * plugin.speedFactor();
        Vector heading = null;
        while (left > 1.0E-6 && !route.isEmpty()) {
            Location wp = route.peekFirst();
            Vector to = wp.toVector().subtract(pos.toVector());
            double len = to.length();
            if (len <= left) {
                pos = wp.clone();
                left -= len;
                route.pollFirst();
                if (len > 1.0E-6) heading = to;
            } else {
                pos.add(to.clone().multiply(left / len));
                heading = to;
                left = 0;
            }
        }
        if (heading == null) return;
        Location l = pos.clone();
        Vector flat = new Vector(heading.getX(), 0, heading.getZ());
        if (flat.lengthSquared() > 1.0E-4) l.setDirection(flat);
        place(l);
    }

    private void footstep(Location at) {
        Block floor = at.clone().subtract(0, 0.5, 0).getBlock();
        Sound s = floor.getType().isAir() ? Sound.BLOCK_STONE_STEP : floor.getBlockData().getSoundGroup().getStepSound();
        target.playSound(at, s, 0.8f, 1f);
    }
}
