package com.example.stalker;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Location;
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
                target.playSound(sound, at.getX(), at.getY(), at.getZ());   // seems to come from where it stood
            } else {
                target.playSound(sound, Sound.Emitter.self());              // right in their ears
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Bad sound key in config (sounds.spotted.key): " + e.getMessage());
        }
    }
}
