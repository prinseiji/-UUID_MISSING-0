package com.example.stalker;

import net.kyori.adventure.text.Component;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

import static org.bukkit.block.BlockFace.*;

/**
 * Faces the player, places a sign, runs for cover. Vanishes the moment the player reads the sign
 * (or after a while if they never do).
 */
public class SignHider extends Behavior {

    private static final List<String> DEFAULT_MESSAGES = List.of(
            "You see me.",
            "No one will believe you.",
            "You won't be alone anymore.",
            "You will keep seeing me, yes?");

    private static final BlockFace[] FACES = {
            SOUTH, SOUTH_SOUTH_WEST, SOUTH_WEST, WEST_SOUTH_WEST,
            WEST, WEST_NORTH_WEST, NORTH_WEST, NORTH_NORTH_WEST,
            NORTH, NORTH_NORTH_EAST, NORTH_EAST, EAST_NORTH_EAST,
            EAST, EAST_SOUTH_EAST, SOUTH_EAST, SOUTH_SOUTH_EAST};

    private Location from;
    private Location cover;
    private Block sign;
    private int phase;
    private int readTicks;

    /** from == null: pick a spot ahead of the player (used by /stalk trigger sign). */
    SignHider(StalkerPlugin plugin, Player target, Location from) {
        super(plugin, target);
        this.from = from;
    }

    @Override
    boolean start() {
        if (from == null) from = Util.spotAhead(target, 16, 24, 25, true);
        if (from == null) {
            why = "No open ground 16-24 blocks ahead of that player to put a sign on.";
            return false;
        }
        cover = Util.findCover(target, from, 14);
        if (cover == null) {
            why = "Nothing nearby to hide behind (needs trees, walls or hills).";
            return false;
        }
        mob = Util.spawnGhost(plugin, target, from);   // starts on the idle animation
        return true;
    }

    @Override
    boolean tick() {
        var cfg = plugin.getConfig();
        switch (phase) {
            case 0 -> {                                   // stand and face the player for a second
                mob.lookAt(target);
                if (ticks >= 20) {
                    sign = placeSign(mob.getLocation());
                    if (sign == null) return true;        // nowhere to put it, give up quietly
                    Models.play(mob, plugin.runAnim());
                    mob.getPathfinder().moveTo(cover, 1.8);
                    phase = 1;
                }
            }
            case 1 -> {                                   // run for cover, then wait to be read
                boolean arrived = mob.getLocation().distanceSquared(cover) < 2.25;
                if (arrived) {
                    Models.play(mob, plugin.idleAnim());
                    if (!Util.hidden(target, mob.getLocation())
                            && Util.angle(target, mob.getEyeLocation()) < 40) return true;   // caught in view, gone
                }
                if (playerIsReading()) {
                    if (++readTicks >= 10) {
                        plugin.expireSign(sign, 20L * cfg.getInt("sign.keep-after-read-seconds", 300));
                        return true;
                    }
                } else {
                    readTicks = 0;
                }
            }
            default -> { }
        }
        if (ticks > 20 * cfg.getInt("sign.give-up-seconds", 150)) {   // never read
            plugin.expireSign(sign, 20L * 60);
            return true;
        }
        return false;
    }

    private boolean playerIsReading() {
        Location s = sign.getLocation().add(0.5, 0.6, 0.5);
        return target.getWorld() == s.getWorld()
                && target.getLocation().distanceSquared(s) < 81          // within 9 blocks
                && Util.angle(target, s) < 20
                && target.hasLineOfSight(s);
    }

    private Block placeSign(Location at) {
        Block b = at.getBlock();
        boolean free = b.getType().isAir() || (b.isPassable() && !b.isLiquid() && !Tag.RAILS.isTagged(b.getType()));
        if (!free || !b.getRelative(BlockFace.DOWN).getType().isSolid()) return null;

        b.setType(Material.DARK_OAK_SIGN, false);
        Rotatable rot = (Rotatable) b.getBlockData();
        rot.setRotation(faceToward(b.getLocation().add(0.5, 0, 0.5), target.getLocation()));
        b.setBlockData(rot, false);

        List<String> messages = plugin.getConfig().getStringList("sign.messages");
        if (messages.isEmpty()) messages = DEFAULT_MESSAGES;
        String message = messages.get(Math.min(plugin.nextSignIndex(target), messages.size() - 1));
        List<String> lines = wrap(message, 14);

        Sign s = (Sign) b.getState();
        SignSide front = s.getSide(Side.FRONT);
        front.setColor(DyeColor.WHITE);
        int first = (4 - lines.size()) / 2;
        for (int i = 0; i < lines.size() && first + i < 4; i++) {
            front.line(first + i, Component.text(lines.get(i)));
        }
        s.setWaxed(true);   // can't be edited, dyed or glowed
        s.getPersistentDataContainer().set(plugin.signKey, PersistentDataType.BYTE, (byte) 1);
        s.update();
        plugin.trackSign(b);
        return b;
    }

    /** The 16-way rotation that makes the sign's front face `to`. */
    private static BlockFace faceToward(Location from, Location to) {
        double yaw = Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()));
        return FACES[Math.floorMod((int) Math.round(yaw / 22.5), 16)];
    }

    private static List<String> wrap(String text, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : text.split(" ")) {
            if (cur.length() > 0 && cur.length() + 1 + w.length() > max) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(w);
        }
        out.add(cur.toString());
        return out;
    }
}
