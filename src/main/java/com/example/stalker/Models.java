package com.example.stalker;

import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.EntityTracker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Every BetterModel call lives in this file, so API changes only ever touch one place. */
public final class Models {
    private static StalkerPlugin plugin;
    private static final Map<UUID, EntityTracker> trackers = new HashMap<>();
    private static final Map<UUID, String> playing = new HashMap<>();

    private Models() {}

    static void init(StalkerPlugin pl) { plugin = pl; }

    public static boolean has(Husk ghost) { return trackers.containsKey(ghost.getUniqueId()); }

    /** Puts the model on the ghost and hides it from everyone except `viewer` (and test-mode admins). */
    public static boolean attach(StalkerPlugin pl, Husk ghost, Player viewer) {
        String id = pl.getConfig().getString("model", "stalker");
        EntityTracker tracker = BetterModel.model(id)
                .map(r -> r.getOrCreate(BukkitAdapter.adapt(ghost)))
                .orElse(null);
        if (tracker == null) {
            pl.getLogger().warning("BetterModel has no model named '" + id + "'. Put " + id
                    + ".bbmodel in plugins/BetterModel/models/ and run /bettermodel reload.");
            return false;
        }
        trackers.put(ghost.getUniqueId(), tracker);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.equals(viewer) && !pl.debugAdmins().contains(p.getUniqueId())) {
                tracker.hide(BukkitAdapter.adapt(p));
            }
        }
        play(ghost, pl.idleAnim());
        return true;
    }

    /** Idempotent: calling it with the animation that's already playing does nothing. */
    public static void play(Husk ghost, String animation) {
        EntityTracker t = trackers.get(ghost.getUniqueId());
        if (t == null) return;
        if (animation.equals(playing.put(ghost.getUniqueId(), animation))) return;
        if (!t.animate(animation)) {
            plugin.getLogger().warning("Model has no animation named '" + animation + "' (names are case sensitive).");
        }
    }

    /** Anyone joining while a ghost is out must not see it. */
    public static void hideFromJoiner(Player joiner) {
        if (plugin.debugAdmins().contains(joiner.getUniqueId())) return;
        var viewer = BukkitAdapter.adapt(joiner);
        for (EntityTracker t : trackers.values()) t.hide(viewer);
    }

    public static void forget(Husk ghost) {
        playing.remove(ghost.getUniqueId());
        EntityTracker t = trackers.remove(ghost.getUniqueId());
        if (t != null) t.close();
    }

    public static void closeAll() {
        for (EntityTracker t : new ArrayList<>(trackers.values())) t.close();
        trackers.clear();
        playing.clear();
    }
}
