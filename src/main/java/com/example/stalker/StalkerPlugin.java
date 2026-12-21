package com.example.stalker;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class StalkerPlugin extends JavaPlugin {

    public NamespacedKey ghostKey;
    private NamespacedKey signCountKey;

    private final Map<UUID, Director> directors = new LinkedHashMap<>();
    private final Set<UUID> autoTargets = new LinkedHashSet<>();
    private final Set<UUID> debugAdmins = new HashSet<>();
    private File targetsFile;
    private Props props;
    private final Set<UUID> allowedHits = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ghostKey = new NamespacedKey(this, "ghost");
        signCountKey = new NamespacedKey(this, "signs_seen");
        targetsFile = new File(getDataFolder(), "targets.yml");
        loadTargets();
        Models.init(this);
        props = new Props(this);

        StalkerCommand command = new StalkerCommand(this);
        var cmd = getCommand("stalk");
        if (cmd != null) {
            cmd.setExecutor(command);
            cmd.setTabCompleter(command);
        }
        getServer().getPluginManager().registerEvents(new GhostListener(this), this);

        getLogger().info(getServer().getPluginManager().isPluginEnabled("packetevents")
                ? "PacketEvents found: fake tab-list entries are on."
                : "PacketEvents is not installed: no fake tab-list entry (everything else still works).");

        for (Player p : Bukkit.getOnlinePlayers()) resume(p);   // e.g. after a /reload
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(directors.keySet())) stopTarget(id, false);
        FakePlayer.closeAll();
        Models.closeAll();
    }

    // ---------------------------------------------------------------- helpers

    String runAnim()  { return getConfig().getString("animations.run", "RUN"); }
    String idleAnim() { return getConfig().getString("animations.idle", "STANDING_STILL"); }
    Props props() { return props; }

    // ---------------------------------------------------------------- test tools

    private boolean frozen;
    private double speedFactor = 1.0;

    boolean frozen() { return frozen; }
    boolean toggleFrozen() { frozen = !frozen; return frozen; }
    double speedFactor() { return speedFactor; }
    void setSpeedFactor(double f) { speedFactor = Math.max(0.05, Math.min(1.0, f)); }

    void setYawOffset(double degrees) {
        getConfig().set("ghost.yaw-offset", degrees);
        saveConfig();
    }

    // ---------------------------------------------------------------- deliberate hits

    void allowHit(UUID ghost) { allowedHits.add(ghost); }
    void clearHit(UUID ghost) { allowedHits.remove(ghost); }
    boolean hitAllowed(UUID ghost) { return allowedHits.contains(ghost); }

    // ---------------------------------------------------------------- test mode

    Set<UUID> debugAdmins() { return debugAdmins; }
    boolean debugging() { return !debugAdmins.isEmpty(); }

    /** @return true if test mode is now on for this admin */
    boolean toggleDebug(Player p) {
        if (!debugAdmins.remove(p.getUniqueId())) {
            debugAdmins.add(p.getUniqueId());
            return true;
        }
        return false;
    }

    /** Progress messages for whoever ran /stalk trigger and anyone in /stalk debug. Silent in normal use. */
    void debugSay(String msg, UUID observer) {
        Set<UUID> to = new HashSet<>(debugAdmins);
        if (observer != null) to.add(observer);
        if (to.isEmpty()) return;
        Component c = Component.text("[Stalker] " + msg, NamedTextColor.GRAY);
        for (UUID id : to) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) p.sendMessage(c);
        }
        getLogger().info(msg);
    }

    // ---------------------------------------------------------------- directors

    Map<UUID, Director> directors() { return directors; }
    Set<UUID> autoTargets() { return autoTargets; }

    private Director newDirector(Player p) {
        Director d = new Director(this, p);
        d.runTaskTimer(this, 0L, 1L);
        directors.put(p.getUniqueId(), d);
        return d;
    }

    /** Auto mode: random behaviors on a timer. Remembered across restarts. */
    public void startAuto(Player p) {
        if (autoTargets.add(p.getUniqueId())) saveTargets();
        Director d = directors.get(p.getUniqueId());
        if (d == null) d = newDirector(p);
        d.auto = true;
    }

    /** Bring a remembered target back (join / reload). */
    public void resume(Player p) {
        if (autoTargets.contains(p.getUniqueId()) && !directors.containsKey(p.getUniqueId())) {
            newDirector(p).auto = true;
        }
    }

    /** Run one behavior right now. Returns null on success, otherwise why it couldn't start. */
    public String trigger(Player p, String type, UUID observer) {
        Director d = directors.get(p.getUniqueId());
        boolean created = false;
        if (d == null) {
            d = newDirector(p);
            created = true;
        }
        String err = d.force(type, observer);
        if (err != null && created) stopTarget(p.getUniqueId(), false);
        return err;
    }

    /** forget = also remove from the saved auto-target list. */
    public void stopTarget(UUID id, boolean forget) {
        Director d = directors.remove(id);
        if (d != null) d.shutdown();
        if (forget && autoTargets.remove(id)) saveTargets();
    }

    public void stopAll() {
        for (UUID id : new ArrayList<>(directors.keySet())) stopTarget(id, true);
        if (!autoTargets.isEmpty()) {
            autoTargets.clear();
            saveTargets();
        }
    }

    void directorFinished(Director d) {
        directors.remove(d.target.getUniqueId(), d);
        d.shutdown();
    }

    // ---------------------------------------------------------------- saved targets

    private void loadTargets() {
        autoTargets.clear();
        if (!targetsFile.exists()) return;
        for (String s : YamlConfiguration.loadConfiguration(targetsFile).getStringList("targets")) {
            try {
                autoTargets.add(UUID.fromString(s));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void saveTargets() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("targets", autoTargets.stream().map(UUID::toString).toList());
        try {
            y.save(targetsFile);
        } catch (IOException e) {
            getLogger().warning("Couldn't save targets.yml: " + e.getMessage());
        }
    }

    /** 0, 1, 2... per player, stored on the player so it survives restarts. */
    int nextSignIndex(Player p) {
        var pdc = p.getPersistentDataContainer();
        int n = pdc.getOrDefault(signCountKey, PersistentDataType.INTEGER, 0);
        pdc.set(signCountKey, PersistentDataType.INTEGER, n + 1);
        return n;
    }
}
