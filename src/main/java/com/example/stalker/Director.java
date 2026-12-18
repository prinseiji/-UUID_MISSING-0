package com.example.stalker;

import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.logging.Level;

/** One per targeted player. Picks a behavior, runs it, waits, repeats (in auto mode). */
public class Director extends BukkitRunnable {

    static final List<String> TYPES = List.of("watcher", "cave", "sign");

    final StalkerPlugin plugin;
    final Player target;
    boolean auto;
    Behavior current;
    private int cooldown;
    private final Random rnd = new Random();

    Director(StalkerPlugin plugin, Player target) {
        this.plugin = plugin;
        this.target = target;
        this.cooldown = 20 * plugin.getConfig().getInt("director.first-delay-seconds", 20);
    }

    static Behavior make(StalkerPlugin pl, String type, Player t) {
        return switch (type.toLowerCase(Locale.ROOT)) {
            case "watcher" -> new Watcher(pl, t);
            case "cave" -> new CaveRunner(pl, t);
            case "sign" -> new SignHider(pl, t, null);
            default -> null;
        };
    }

    @Override
    public void run() {
        if (!target.isOnline()) {
            plugin.stopTarget(target.getUniqueId(), false);
            return;
        }

        if (current == null) {
            if (!auto) {
                plugin.directorFinished(this);   // one-shot trigger is done
                return;
            }
            if (--cooldown > 0) return;
            pickRandom();
            return;
        }

        current.ticks++;
        boolean done;
        try {
            done = current.lost() || current.tick();
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Behavior failed: " + current.getClass().getSimpleName(), ex);
            done = true;
        }
        if (!done) return;

        Behavior finished = current;
        finished.cleanup();
        current = null;
        cooldown = randomCooldown();

        // spotted from afar -> sometimes leave a sign
        if (finished instanceof Watcher w && w.spotted
                && rnd.nextDouble() < plugin.getConfig().getDouble("sign.chance-after-spotted", 0.6)) {
            Behavior sign = new SignHider(plugin, target, w.lastLoc);
            if (begin(sign)) current = sign;
        }
    }

    /** Interrupt whatever is happening and run this behavior now. Null = started, else the reason. */
    String force(String type) {
        Behavior b = make(plugin, type, target);
        if (b == null) return "Unknown behavior '" + type + "'. Use: " + String.join(", ", TYPES);
        if (current != null) {
            current.cleanup();
            current = null;
        }
        if (!begin(b)) return b.why();
        current = b;
        return null;
    }

    private boolean begin(Behavior b) {
        try {
            if (b.start()) return true;
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Behavior failed to start: " + b.getClass().getSimpleName(), ex);
            b.why = "It errored while starting. Check the console.";
        }
        b.cleanup();
        return false;
    }

    private void pickRandom() {
        List<String> pool = new ArrayList<>(plugin.getConfig().getStringList("director.pool"));
        if (pool.isEmpty()) pool = new ArrayList<>(List.of("watcher", "cave"));
        Collections.shuffle(pool, rnd);
        for (String type : pool) {
            Behavior b = make(plugin, type, target);
            if (b != null && begin(b)) {
                current = b;
                return;
            }
        }
        cooldown = 20 * 10;   // nothing fit right now, try again soon
    }

    private int randomCooldown() {
        int min = plugin.getConfig().getInt("director.cooldown-min-seconds", 60);
        int max = plugin.getConfig().getInt("director.cooldown-max-seconds", 180);
        return 20 * (min + rnd.nextInt(Math.max(1, max - min + 1)));
    }

    String status() {
        String mode = auto ? "auto" : "one-shot";
        if (current != null) return mode + ", running " + current.getClass().getSimpleName();
        return mode + ", next visit in ~" + Math.max(0, cooldown / 20) + "s";
    }

    void shutdown() {
        if (current != null) {
            current.cleanup();
            current = null;
        }
        cancel();
    }
}
