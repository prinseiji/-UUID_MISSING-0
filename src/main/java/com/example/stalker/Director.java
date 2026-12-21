package com.example.stalker;

import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.logging.Level;

/** One per targeted player. Picks a behavior, runs it, waits, repeats (in auto mode). */
public class Director extends BukkitRunnable {

    static final List<String> TYPES = List.of("watcher", "runner", "behind", "prop", "sign", "jukebox", "showcase");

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
            case "runner", "cave" -> new Runner(pl, t);
            case "behind" -> new BehindYou(pl, t);
            case "prop" -> new Prop(pl, t, null, null);
            case "sign" -> new Prop(pl, t, "sign", null);
            case "jukebox" -> new Prop(pl, t, "jukebox", null);
            case "showcase" -> new Showcase(pl, t);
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

        if (plugin.frozen()) return;   // /stalk freeze: ghosts hold still and every timer pauses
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

        // spotted from afar -> sometimes something is left where it stood, once nobody is looking
        if (finished instanceof Watcher w && w.spotted
                && rnd.nextDouble() < plugin.getConfig().getDouble("watcher.prop-chance-after-spotted", 0.5)) {
            Behavior prop = new Prop(plugin, target, null, w.lastLoc);
            prop.observer = finished.observer;
            if (begin(prop)) current = prop;
        }
    }

    /** Interrupt whatever is happening and run this behavior now. Null = started, else the reason. */
    String force(String type, UUID observer) {
        Behavior b = make(plugin, type, target);
        if (b == null) return "Unknown behavior '" + type + "'. Use: " + String.join(", ", TYPES);
        b.observer = observer;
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
        var cfg = plugin.getConfig();
        Map<String, Double> weights = new LinkedHashMap<>();
        var sec = cfg.getConfigurationSection("director.weights");
        if (sec != null) {
            for (String k : sec.getKeys(false)) weights.put(k.toLowerCase(Locale.ROOT), sec.getDouble(k));
        }
        if (weights.isEmpty()) {
            weights.put("watcher", 3.0);
            weights.put("runner", 2.0);
            weights.put("behind", 2.0);
            weights.put("prop", 2.0);
        }
        boolean under = Util.isUnderground(target);
        weights.computeIfPresent("runner", (k, v) -> under ? v * cfg.getDouble("director.underground-runner-multiplier", 4) : v);
        weights.computeIfPresent("watcher", (k, v) -> under ? v * cfg.getDouble("director.underground-watcher-multiplier", 0.3) : v);
        weights.values().removeIf(v -> v <= 0);

        // draw behaviors in weighted-random order until one can actually start
        while (!weights.isEmpty()) {
            double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
            double r = rnd.nextDouble() * total;
            String chosen = null;
            for (var e : weights.entrySet()) {
                chosen = e.getKey();
                r -= e.getValue();
                if (r <= 0) break;
            }
            weights.remove(chosen);
            Behavior b = make(plugin, chosen, target);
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
