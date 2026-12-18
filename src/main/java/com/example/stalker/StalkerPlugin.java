package com.example.stalker;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class StalkerPlugin extends JavaPlugin {

    public NamespacedKey ghostKey;
    public NamespacedKey signKey;
    private NamespacedKey signCountKey;

    private final Map<UUID, Director> directors = new LinkedHashMap<>();
    private final Set<UUID> autoTargets = new LinkedHashSet<>();
    private final Set<Block> signs = new HashSet<>();
    private File targetsFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ghostKey = new NamespacedKey(this, "ghost");
        signKey = new NamespacedKey(this, "ghost_sign");
        signCountKey = new NamespacedKey(this, "signs_seen");
        targetsFile = new File(getDataFolder(), "targets.yml");
        loadTargets();
        Models.init(this);

        StalkerCommand command = new StalkerCommand(this);
        var cmd = getCommand("stalk");
        if (cmd != null) {
            cmd.setExecutor(command);
            cmd.setTabCompleter(command);
        }
        getServer().getPluginManager().registerEvents(new GhostListener(this), this);

        for (Player p : Bukkit.getOnlinePlayers()) resume(p);   // e.g. after a /reload
    }

    @Override
    public void onDisable() {
        for (UUID id : new ArrayList<>(directors.keySet())) stopTarget(id, false);
        for (Block b : new ArrayList<>(signs)) removeSign(b);
        Models.closeAll();
    }

    // ---------------------------------------------------------------- config helpers

    String runAnim()  { return getConfig().getString("animations.run", "RUN"); }
    String idleAnim() { return getConfig().getString("animations.idle", "STANDING_STILL"); }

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
    public String trigger(Player p, String type) {
        Director d = directors.get(p.getUniqueId());
        boolean created = false;
        if (d == null) {
            d = newDirector(p);
            created = true;
        }
        String err = d.force(type);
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

    // ---------------------------------------------------------------- signs

    /** 0, 1, 2... per player, stored on the player so it survives restarts. */
    int nextSignIndex(Player p) {
        var pdc = p.getPersistentDataContainer();
        int n = pdc.getOrDefault(signCountKey, PersistentDataType.INTEGER, 0);
        pdc.set(signCountKey, PersistentDataType.INTEGER, n + 1);
        return n;
    }

    void trackSign(Block b) { signs.add(b); }

    void expireSign(Block b, long delayTicks) {
        if (b == null) return;
        if (!isEnabled()) {
            removeSign(b);
            return;
        }
        Bukkit.getScheduler().runTaskLater(this, () -> removeSign(b), delayTicks);
    }

    private void removeSign(Block b) {
        if (signs.remove(b) && b.getState() instanceof Sign) b.setType(Material.AIR, false);
    }

    /** Removes our signs left behind by a crash. */
    void sweepChunk(Chunk chunk) {
        for (BlockState bs : chunk.getTileEntities()) {
            if (bs instanceof Sign s
                    && s.getPersistentDataContainer().has(signKey, PersistentDataType.BYTE)
                    && !signs.contains(bs.getBlock())) {
                Block b = bs.getBlock();
                Bukkit.getScheduler().runTask(this, () -> b.setType(Material.AIR, false));
            }
        }
    }
}
