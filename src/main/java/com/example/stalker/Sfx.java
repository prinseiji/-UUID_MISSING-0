package com.example.stalker;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.bukkit.entity.Player;

/** Sounds, heard only by the target. A key can be a vanilla event or one from a resource pack. */
public final class Sfx {
    private Sfx() {}

    /** The moment a watcher is spotted. */
    public static void spotted(StalkerPlugin plugin, Player target, Location at) {
        var cfg = plugin.getConfig();
        if (!cfg.getBoolean("sounds.spotted.enabled", true)) return;
        try {
            Sound sound = Sound.sound(
                    Key.key(cfg.getString("sounds.spotted.key", "stalker:spotted")),
                    Sound.Source.AMBIENT,
                    (float) cfg.getDouble("sounds.spotted.volume", 1.0),
                    (float) cfg.getDouble("sounds.spotted.pitch", 1.0));
            if (cfg.getBoolean("sounds.spotted.positional", true)) {
                // Comes from the ghost's direction, but never further than max-distance away: a sound played at the
                // ghost itself, 20-30 blocks off, would be too quiet to hear.
                Location eye = target.getEyeLocation();
                Vector toGhost = at.toVector().subtract(eye.toVector());
                double max = cfg.getDouble("sounds.spotted.max-distance", 6);
                if (toGhost.length() > max && toGhost.lengthSquared() > 0.0001) toGhost.normalize().multiply(max);
                Location src = eye.clone().add(toGhost);
                target.playSound(sound, src.getX(), src.getY(), src.getZ());
            } else {
                target.playSound(sound, Sound.Emitter.self());              // right in their ears
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Bad sound key in config (sounds.spotted.key): " + e.getMessage());
        }
    }
}
