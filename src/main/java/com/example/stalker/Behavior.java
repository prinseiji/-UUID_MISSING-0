package com.example.stalker;

import org.bukkit.entity.Husk;
import org.bukkit.entity.Player;

public abstract class Behavior {
    protected final StalkerPlugin plugin;
    protected final Player target;
    protected Husk mob;
    protected int ticks;
    /** Shown to the admin when start() returns false. */
    protected String why = "Conditions weren't right. Try again or move somewhere else.";
    private boolean fogged;

    Behavior(StalkerPlugin plugin, Player target) {
        this.plugin = plugin;
        this.target = target;
    }

    /** false = conditions not met (set `why`). */
    abstract boolean start();

    /** called every tick. true = finished. */
    abstract boolean tick();

    String why() { return why; }

    boolean lost() {
        return mob != null && (mob.isDead() || !mob.isValid() || mob.getWorld() != target.getWorld());
    }

    protected void fogOn() {
        fogged = true;
        Fog.on(plugin, target, plugin.getConfig().getInt("fog.chunks", 3));
    }

    protected void fogOff() {
        fogged = false;
        Fog.off(plugin, target);
    }

    void cleanup() {
        if (mob != null) {
            Models.forget(mob);
            mob.remove();
        }
        if (fogged) fogOff();
    }
}
