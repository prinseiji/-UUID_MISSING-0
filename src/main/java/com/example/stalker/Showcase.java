package com.example.stalker;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/** Test only: shows the model a few blocks in front of the player, idle then running, to check the model itself works. */
public class Showcase extends Behavior {

    Showcase(StalkerPlugin plugin, Player target) { super(plugin, target); }

    @Override
    boolean start() {
        Location spot = Util.spotAhead(target, 4, 7, 20, true);
        if (spot == null) {
            why = "No open floor a few blocks in front of that player.";
            return false;
        }
        mob = spawnGhost(spot);
        say(Models.has(mob)
                ? "model attached, standing " + Util.describe(target, spot) + ". Idle for 4s, then RUN for 4s."
                : "ghost spawned " + Util.describe(target, spot) + " but with no model.");
        return true;
    }

    @Override
    boolean tick() {
        mob.lookAt(target);
        if (ticks == 80) Models.play(mob, plugin.runAnim());
        return ticks > 160;
    }
}
