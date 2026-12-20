package com.example.stalker;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Makes the ghost look like a player who joined: join/leave message and a tab-list entry, only for the target. */
public final class FakePlayer {
    private static final Map<UUID, UUID> tabEntries = new HashMap<>();   // target -> fake profile id
    private static boolean tabBroken;

    private FakePlayer() {}

    static String name(StalkerPlugin pl) { return pl.getConfig().getString("ghost.name", "[UUID_MISSING]"); }

    private static boolean tabAvailable() {
        return !tabBroken && Bukkit.getPluginManager().isPluginEnabled("packetevents");
    }

    public static void join(StalkerPlugin pl, Player target) {
        if (!target.isOnline()) return;
        var cfg = pl.getConfig();

        if (cfg.getBoolean("ghost.fake-tab-entry", true) && !tabAvailable()) {
            pl.debugSay(tabBroken
                    ? "no fake tab entry: it failed earlier, see the console."
                    : "no fake tab entry: the PacketEvents plugin isn't installed on the server.", null);
        }
        if (cfg.getBoolean("ghost.fake-tab-entry", true) && tabAvailable() && !tabEntries.containsKey(target.getUniqueId())) {
            UUID fake = UUID.randomUUID();
            try {
                FakeTab.add(target, fake, name(pl));
                tabEntries.put(target.getUniqueId(), fake);
            } catch (Throwable t) {
                tabBroken = true;
                pl.getLogger().warning("Fake tab entry failed, disabling it for this session: " + t);
            }
        }
        if (cfg.getBoolean("ghost.fake-join-message", true)) {
            target.sendMessage(Component.translatable("multiplayer.player.joined", Component.text(name(pl)))
                    .color(NamedTextColor.YELLOW));
        }
    }

    public static void leave(StalkerPlugin pl, Player target) {
        UUID fake = tabEntries.remove(target.getUniqueId());
        if (fake != null && target.isOnline()) {
            try {
                FakeTab.remove(target, fake);
            } catch (Throwable ignored) {
            }
        }
        if (target.isOnline() && pl.getConfig().getBoolean("ghost.fake-leave-message", true)) {
            target.sendMessage(Component.translatable("multiplayer.player.left", Component.text(name(pl)))
                    .color(NamedTextColor.YELLOW));
        }
    }

    public static void closeAll() {
        for (var e : new ArrayList<>(tabEntries.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) continue;
            try {
                FakeTab.remove(p, e.getValue());
            } catch (Throwable ignored) {
            }
        }
        tabEntries.clear();
    }
}
