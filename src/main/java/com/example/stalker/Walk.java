package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.*;

/** Flood-fills the floor a mob could actually walk on, so spawn points are always reachable. */
public final class Walk {
    private Walk() {}

    public record Node(Location loc, Node parent, int steps) {}

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[] DYS = {0, 1, -1, -2, -3};

    public static List<Node> reachable(Location start, int maxSteps, int maxNodes) {
        World w = start.getWorld();
        Map<Long, Node> seen = new HashMap<>();
        ArrayDeque<Node> queue = new ArrayDeque<>();
        List<Node> out = new ArrayList<>();

        Node root = new Node(start, null, 0);
        seen.put(key(start.getBlockX(), start.getBlockY(), start.getBlockZ()), root);
        queue.add(root);

        while (!queue.isEmpty()) {
            Node n = queue.poll();
            out.add(n);
            if (n.steps() >= maxSteps) continue;
            int x = n.loc().getBlockX(), y = n.loc().getBlockY(), z = n.loc().getBlockZ();

            for (int[] d : DIRS) {
                int nx = x + d[0], nz = z + d[1];
                if (!w.isChunkLoaded(nx >> 4, nz >> 4)) continue;
                for (int dy : DYS) {
                    int ny = y + dy;
                    if (!standable(w, nx, ny, nz)) continue;
                    if (dy == 1 && !open(w, x, y + 2, z)) break;                 // no headroom to hop up
                    if (dy < 0 && !columnOpen(w, nx, ny, y + 1, nz)) continue;   // can't step off into that drop
                    long k = key(nx, ny, nz);
                    if (!seen.containsKey(k) && seen.size() < maxNodes) {
                        Node next = new Node(new Location(w, nx + 0.5, ny, nz + 0.5), n, n.steps() + 1);
                        seen.put(k, next);
                        queue.add(next);
                    }
                    break;   // first workable height wins
                }
            }
        }
        return out;
    }

    /** The locations from `n` back to the root (where the flood fill started), in that order. */
    public static List<Location> chain(Node n) {
        List<Location> out = new ArrayList<>();
        for (Node c = n; c != null; c = c.parent()) out.add(c.loc());
        return out;
    }

    private static boolean open(World w, int x, int y, int z) {
        Block b = w.getBlockAt(x, y, z);
        return b.isPassable() && !b.isLiquid();
    }

    private static boolean columnOpen(World w, int x, int fromY, int toY, int z) {
        for (int y = fromY; y <= toY; y++) if (!open(w, x, y, z)) return false;
        return true;
    }

    /** Feet and head free, solid floor underneath. */
    private static boolean standable(World w, int x, int y, int z) {
        return open(w, x, y, z) && open(w, x, y + 1, z) && w.getBlockAt(x, y - 1, z).getType().isSolid();
    }

    private static long key(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38) | (((long) z & 0x3FFFFFFL) << 12) | ((y + 2048) & 0xFFFL);
    }
}
