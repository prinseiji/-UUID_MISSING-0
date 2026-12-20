package com.example.stalker;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import org.bukkit.entity.Player;

import java.util.EnumSet;
import java.util.UUID;

/**
 * The only file that touches PacketEvents. It is only ever used if the PacketEvents plugin is installed,
 * so the rest of the plugin works fine without it.
 */
final class FakeTab {
    private FakeTab() {}

    /** Adds a tab-list entry that only `viewer` receives. */
    static void add(Player viewer, UUID fakeId, String name) {
        String shown = name.length() > 16 ? name.substring(0, 16) : name;   // profile names max out at 16
        var info = new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                new UserProfile(fakeId, shown), true, 0, GameMode.SURVIVAL, null, null);
        var packet = new WrapperPlayServerPlayerInfoUpdate(
                EnumSet.of(WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                        WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED,
                        WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LATENCY,
                        WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_GAME_MODE),
                info);
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
    }

    static void remove(Player viewer, UUID fakeId) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, new WrapperPlayServerPlayerInfoRemove(fakeId));
    }
}
