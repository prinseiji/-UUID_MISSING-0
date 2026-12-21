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
                ? "model attached, standing " + Util.describe(target, spot) + ". Idle 4s, run 4s, repeating. If it isn't facing you, try /stalk yaw 90 (or -90, 180)."
                : "ghost spawned " + Util.describe(target, spot) + " but with no model.");
        return true;
    }

    @Override
    boolean tick() {
        if (ticks % 2 == 0) faceTarget();   // re-applied constantly, so /stalk yaw shows its effect live
        Models.play(mob, (ticks / 80) % 2 == 0 ? plugin.idleAnim() : plugin.runAnim());   // 4s idle, 4s run, repeat
        return ticks > 20 * plugin.getConfig().getInt("showcase-seconds", 30);
    }
}
