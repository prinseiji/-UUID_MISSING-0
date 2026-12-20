package com.example.stalker;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public class StalkerCommand implements CommandExecutor, TabCompleter {
    private final StalkerPlugin plugin;

    StalkerCommand(StalkerPlugin plugin) { this.plugin = plugin; }

    private static void say(CommandSender s, String text) { s.sendMessage(Component.text(text, NamedTextColor.GRAY)); }

    private static void bad(CommandSender s, String text) { s.sendMessage(Component.text(text, NamedTextColor.RED)); }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start" -> start(sender, args);
            case "stop" -> stop(sender, args);
            case "trigger" -> trigger(sender, args);
            case "list" -> list(sender);
            case "debug" -> debug(sender);
            case "props" -> plugin.props().list(sender);
            case "cleanup" -> say(sender, "Removed " + plugin.props().cleanup() + " prop(s).");
            case "reload" -> {
                plugin.reloadConfig();
                say(sender, "Config reloaded. (Changed the model file? Run /bettermodel reload too.)");
            }
            default -> {   // shorthand: /stalk <player>
                if (Bukkit.getPlayerExact(args[0]) != null) start(sender, new String[]{"start", args[0]});
                else help(sender);
            }
        }
        return true;
    }

    private void help(CommandSender s) {
        say(s, "/stalk start <player>                 auto mode: random visits on a timer");
        say(s, "/stalk stop <player|all>              stop and forget");
        say(s, "/stalk trigger <" + String.join("|", Director.TYPES) + "> <player>");
        say(s, "     run one behavior now. 'showcase' just shows the model so you can check it works.");
        say(s, "/stalk debug                          test mode: outlines the ghost and explains what it's doing");
        say(s, "/stalk props   /stalk cleanup         list / remove every sign and jukebox it left behind");
        say(s, "/stalk list    /stalk reload");
    }

    private void debug(CommandSender s) {
        if (!(s instanceof Player p)) { bad(s, "Only players can use test mode."); return; }
        boolean on = plugin.toggleDebug(p);
        say(s, on
                ? "Test mode ON. Ghosts get a glowing outline (the target sees it too) and you'll get play-by-play messages."
                : "Test mode OFF.");
    }

    private void start(CommandSender s, String[] a) {
        if (a.length < 2) { bad(s, "Usage: /stalk start <player>"); return; }
        Player t = Bukkit.getPlayerExact(a[1]);
        if (t == null) { bad(s, a[1] + " isn't online."); return; }
        plugin.startAuto(t);
        say(s, "Auto-stalking " + t.getName() + ". First visit in about "
                + plugin.getConfig().getInt("director.first-delay-seconds", 20) + "s.");
    }

    private void stop(CommandSender s, String[] a) {
        if (a.length < 2) { bad(s, "Usage: /stalk stop <player|all>"); return; }
        if (a[1].equalsIgnoreCase("all")) {
            plugin.stopAll();
            say(s, "Stopped everyone.");
            return;
        }
        OfflinePlayer op = Bukkit.getOfflinePlayerIfCached(a[1]);
        if (op == null) { bad(s, "Don't know a player called " + a[1] + "."); return; }
        plugin.stopTarget(op.getUniqueId(), true);
        say(s, "Stopped " + a[1] + ".");
    }

    private void trigger(CommandSender s, String[] a) {
        if (a.length < 3) {
            bad(s, "Usage: /stalk trigger <" + String.join("|", Director.TYPES) + "> <player>");
            return;
        }
        Player t = Bukkit.getPlayerExact(a[2]);
        if (t == null) { bad(s, a[2] + " isn't online."); return; }
        UUID observer = s instanceof Player p ? p.getUniqueId() : null;
        String err = plugin.trigger(t, a[1], observer);
        if (err == null) say(s, "Started " + a[1].toLowerCase(Locale.ROOT) + " for " + t.getName() + ".");
        else bad(s, "Couldn't start: " + err);
    }

    private void list(CommandSender s) {
        if (plugin.directors().isEmpty() && plugin.autoTargets().isEmpty()) {
            say(s, "Nobody is being stalked.");
            return;
        }
        plugin.directors().forEach((id, d) -> say(s, "- " + d.target.getName() + " (" + d.status() + ")"));
        for (UUID id : plugin.autoTargets()) {
            if (plugin.directors().containsKey(id)) continue;
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            say(s, "- " + (op.getName() != null ? op.getName() : id.toString()) + " (saved, offline)");
        }
    }

    private static List<String> online() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        String cur = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            out.addAll(List.of("start", "stop", "trigger", "list", "debug", "props", "cleanup", "reload"));
            out.addAll(online());
        } else if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "start" -> out.addAll(online());
                case "stop" -> { out.add("all"); out.addAll(online()); }
                case "trigger" -> out.addAll(Director.TYPES);
                default -> { }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("trigger")) {
            out.addAll(online());
        }
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(cur));
        return out;
    }
}
