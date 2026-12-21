package com.example.stalker;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Jukebox;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.bukkit.block.BlockFace.*;

/** Things left in the world while nobody is looking. They stay until /stalk cleanup. */
public final class Props {

    private record Entry(String world, int x, int y, int z, String type) {
        String encode() { return world + ";" + x + ";" + y + ";" + z + ";" + type; }

        static Entry decode(String s) {
            String[] p = s.split(";");
            if (p.length != 5) return null;
            try {
                return new Entry(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]), p[4]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    private static final BlockFace[] FACES = {
            SOUTH, SOUTH_SOUTH_WEST, SOUTH_WEST, WEST_SOUTH_WEST,
            WEST, WEST_NORTH_WEST, NORTH_WEST, NORTH_NORTH_WEST,
            NORTH, NORTH_NORTH_EAST, NORTH_EAST, EAST_NORTH_EAST,
            EAST, EAST_SOUTH_EAST, SOUTH_EAST, SOUTH_SOUTH_EAST};

    private static final List<String> DEFAULT_MESSAGES = List.of(
            "they took my skin.",
            "check your tab list",
            "im here",
            "who are you looking at",
            "i exist",
            "its either me or you",
            "can i take your place",
            "give me back my skin",
            "im stuck",
            "please stay");

    private final StalkerPlugin plugin;
    private final File file;
    private final List<Entry> entries = new ArrayList<>();

    Props(StalkerPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "props.yml");
        if (file.exists()) {
            for (String s : YamlConfiguration.loadConfiguration(file).getStringList("props")) {
                Entry e = Entry.decode(s);
                if (e != null) entries.add(e);
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("props", entries.stream().map(Entry::encode).toList());
        try {
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Couldn't save props.yml: " + e.getMessage());
        }
    }

    String randomKind() {
        List<String> pool = new ArrayList<>(plugin.getConfig().getStringList("props.pool"));
        pool.removeIf(k -> !k.equals("sign") && !k.equals("jukebox"));
        return pool.isEmpty() ? null : pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    /** Puts the prop at (or right next to) `spot`. Returns where it ended up, or null if nothing fit. */
    Location place(String kind, Location spot, Player target) {
        Block base = spot.getBlock();
        List<Block> tries = List.of(base, base.getRelative(1, 0, 0), base.getRelative(-1, 0, 0),
                base.getRelative(0, 0, 1), base.getRelative(0, 0, -1));
        for (Block b : tries) {
            if (!free(b) || !b.getRelative(BlockFace.DOWN).getType().isSolid()) continue;
            boolean ok = kind.equals("sign") ? placeSign(b, target) : placeJukebox(b);
            if (!ok) continue;
            entries.add(new Entry(b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), kind));
            save();
            return b.getLocation().add(0.5, 0, 0.5);
        }
        return null;
    }

    private static boolean free(Block b) {
        return b.getType().isAir() || (b.isPassable() && !b.isLiquid() && !Tag.RAILS.isTagged(b.getType()));
    }

    private boolean placeSign(Block b, Player target) {
        b.setType(Material.DARK_OAK_SIGN, false);
        Rotatable rot = (Rotatable) b.getBlockData();
        rot.setRotation(faceToward(b.getLocation().add(0.5, 0, 0.5), target.getLocation()));
        b.setBlockData(rot, false);

        var cfg = plugin.getConfig();
        List<String> messages = cfg.getStringList("props.sign.messages");
        if (messages.isEmpty()) messages = DEFAULT_MESSAGES;
        int n = plugin.nextSignIndex(target);
        String message = cfg.getString("props.sign.order", "sequence").equalsIgnoreCase("random")
                ? messages.get(ThreadLocalRandom.current().nextInt(messages.size()))
                : messages.get(Math.min(n, messages.size() - 1));
        // players type in lowercase: "They took my skin." -> "they took my skin."
        if (cfg.getBoolean("props.sign.lowercase-first-letter", true) && !message.isEmpty()) {
            message = Character.toLowerCase(message.charAt(0)) + message.substring(1);
        }
        List<String> lines = wrap(message, 14);

        Sign s = (Sign) b.getState();
        SignSide front = s.getSide(Side.FRONT);
        front.setColor(DyeColor.WHITE);
        int first = (4 - lines.size()) / 2;
        for (int i = 0; i < lines.size() && first + i < 4; i++) {
            front.line(first + i, Component.text(lines.get(i)));
        }
        s.setWaxed(true);   // can't be edited, dyed or glowed
        s.update();
        return true;
    }

    private boolean placeJukebox(Block b) {
        b.setType(Material.JUKEBOX, false);
        if (!(b.getState() instanceof Jukebox jb)) {
            b.setType(Material.AIR, false);
            return false;
        }
        Material disc = Material.matchMaterial(plugin.getConfig().getString("props.jukebox.disc", "MUSIC_DISC_11"));
        if (disc == null || !disc.isRecord()) disc = Material.MUSIC_DISC_11;
        jb.setRecord(new ItemStack(disc));
        jb.update(true, false);
        if (plugin.getConfig().getBoolean("props.jukebox.play", true) && b.getState() instanceof Jukebox loaded) {
            loaded.startPlaying();
        }
        return true;
    }

    /** The 16-way rotation that makes the sign's front face `to`. */
    private static BlockFace faceToward(Location from, Location to) {
        double yaw = Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()));
        return FACES[Math.floorMod((int) Math.round(yaw / 22.5), 16)];
    }

    /** Splits text over as few sign lines as it fits on, and as evenly as possible. */
    private static List<String> wrap(String text, int max) {
        String[] words = text.trim().split("\\s+");
        for (int lines = 1; lines <= 4; lines++) {
            List<String> r = balanced(words, 0, lines, max);
            if (r != null) return r;
        }
        return List.of(text);   // too long for a sign: it just gets cut off
    }

    private static List<String> balanced(String[] w, int from, int lines, int max) {
        if (lines == 1) {
            String line = String.join(" ", Arrays.copyOfRange(w, from, w.length));
            return line.length() <= max ? List.of(line) : null;
        }
        List<String> best = null;
        long bestScore = Long.MAX_VALUE;
        for (int i = from; i <= w.length - lines; i++) {
            String first = String.join(" ", Arrays.copyOfRange(w, from, i + 1));
            if (first.length() > max) break;
            List<String> rest = balanced(w, i + 1, lines - 1, max);
            if (rest == null) continue;
            List<String> all = new ArrayList<>();
            all.add(first);
            all.addAll(rest);
            long score = 0;
            for (String l : all) score += (long) (max - l.length()) * (max - l.length());
            if (score < bestScore) {
                bestScore = score;
                best = all;
            }
        }
        return best;
    }

    /** Removes every prop we placed (that still exists). Returns how many. */
    int cleanup() {
        int removed = 0;
        Iterator<Entry> it = entries.iterator();
        while (it.hasNext()) {
            Entry e = it.next();
            World w = Bukkit.getWorld(e.world());
            if (w == null) continue;   // world not loaded: keep the entry for later
            Block b = w.getBlockAt(e.x(), e.y(), e.z());
            boolean match = e.type().equals("sign") ? Tag.SIGNS.isTagged(b.getType()) : b.getType() == Material.JUKEBOX;
            if (match) {
                if (b.getState() instanceof Jukebox jb) jb.stopPlaying();
                b.setType(Material.AIR, false);
                removed++;
            }
            it.remove();
        }
        save();
        return removed;
    }

    void list(CommandSender to) {
        if (entries.isEmpty()) {
            to.sendMessage(Component.text("No props placed.", NamedTextColor.GRAY));
            return;
        }
        to.sendMessage(Component.text(entries.size() + " prop(s) placed:", NamedTextColor.GRAY));
        int shown = 0;
        for (Entry e : entries) {
            if (++shown > 15) {
                to.sendMessage(Component.text("...and " + (entries.size() - 15) + " more.", NamedTextColor.GRAY));
                break;
            }
            to.sendMessage(Component.text("- " + e.type() + " in " + e.world() + " at " + e.x() + " " + e.y() + " " + e.z(),
                    NamedTextColor.GRAY));
        }
    }
}
