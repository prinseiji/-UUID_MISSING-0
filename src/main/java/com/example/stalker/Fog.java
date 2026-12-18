package com.example.stalker;

import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Vanilla has no per-player fog dial, but the client sizes its fog from the view distance the server
 * sends it. We step that down one chunk per second so the fog creeps in, and back up to clear it.
 */
public final class Fog {
    private static final Map<UUID, BukkitTask> ramps = new HashMap<>();

    private Fog() {}

    /** chunks: 2 and up. 3 = thick, 4 = subtle. 0 or less = no fog. */
    public static void on(StalkerPlugin pl, Player p, int chunks) {
        if (chunks <= 0) return;
        ramp(pl, p, Math.max(2, chunks));
    }

    public static void off(StalkerPlugin pl, Player p) {
        ramp(pl, p, p.getWorld().getSendViewDistance());
    }

    private static void ramp(StalkerPlugin pl, Player p, int goal) {
        BukkitTask old = ramps.remove(p.getUniqueId());
        if (old != null) old.cancel();
        if (!p.isOnline()) return;

        if (!pl.isEnabled()) {          // shutting down: no scheduling allowed, just snap
            p.setSendViewDistance(goal);
            return;
        }
        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                int cur = p.getSendViewDistance();
                if (!p.isOnline() || cur == goal) {
                    cancel();
                    ramps.remove(p.getUniqueId());
                    return;
                }
                p.setSendViewDistance(cur + Integer.signum(goal - cur));
            }
        }.runTaskTimer(pl, 0L, 20L);
        ramps.put(p.getUniqueId(), task);
    }
}
