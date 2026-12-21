package com.example.stalker;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;

public class GhostListener implements Listener {
    private final StalkerPlugin plugin;

    GhostListener(StalkerPlugin plugin) { this.plugin = plugin; }

    private boolean isGhost(Entity e) {
        return e.getPersistentDataContainer().has(plugin.ghostKey, PersistentDataType.BYTE);
    }

    // It can never hurt anyone.
    @EventHandler
    public void onDamage(EntityDamageByEntityEvent e) {
        // Only the "behind you" behavior can hit, once, and only while it has switched this on for itself.
        if (isGhost(e.getDamager()) && !plugin.hitAllowed(e.getDamager().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onTarget(EntityTargetEvent e) {
        if (isGhost(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Models.hideFromJoiner(p);   // a ghost that's already out must not show for newcomers
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) plugin.resume(p);
        }, 100L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.debugAdmins().remove(e.getPlayer().getUniqueId());
        plugin.stopTarget(e.getPlayer().getUniqueId(), false);   // stays on the saved list
    }
}
