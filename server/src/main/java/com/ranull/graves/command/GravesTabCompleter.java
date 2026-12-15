package com.ranull.graves.command;

import com.ranull.graves.Graves;
import dev.cwhead.GravesX.command.subtabcomplete.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Handles tab completion for the {@code /graves} command by dispatching to the registered
 * {@link GravesSubTabCompleter}s.
 */
public class GravesTabCompleter implements TabCompleter {
    private final List<GravesSubTabCompleter> subTabCompleters = new ArrayList<>();
    private final Map<String, GravesSubTabCompleter> subTabCompletersByAlias = new HashMap<>();

    /**
     * @param plugin The Graves plugin instance.
     */
    public GravesTabCompleter(Graves plugin) {
        // Registration order is the order of first-argument suggestions.
        register(new HelpTabCompleter(plugin));
        register(new NetworkTabCompleter(plugin));
        register(new TeleportTabCompleter(plugin));
        register(new TeleportOfflineTabCompleter(plugin));
        register(new ImportTabCompleter(plugin));
        register(new MigrationTabCompleter(plugin));
        register(new ListTabCompleter(plugin));
        register(new VirtualTabCompleter(plugin));
        register(new ReloadTabCompleter(plugin));
        register(new DumpTabCompleter(plugin));
        register(new DebugTabCompleter(plugin));
        register(new CleanupTabCompleter(plugin));
        register(new PurgeTabCompleter(plugin));
        register(new AddonTabCompleter(plugin));
        register(new CountTabCompleter(plugin));
        register(new GiveTokenTabCompleter(plugin));
    }

    /**
     * Registers a sub tab completer under its name and all of its aliases.
     *
     * @param subTabCompleter The sub tab completer to register.
     */
    public void register(GravesSubTabCompleter subTabCompleter) {
        subTabCompleters.add(subTabCompleter);
        for (String alias : subTabCompleter.getAliases()) {
            subTabCompletersByAlias.put(alias.toLowerCase(Locale.ROOT), subTabCompleter);
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender commandSender, @NotNull Command command,
                                      @NotNull String string, @NotNull String[] args) {
        List<String> stringList = new ArrayList<>();

        if (args.length == 1) {
            for (GravesSubTabCompleter subTabCompleter : subTabCompleters) {
                if (subTabCompleter.isVisible(commandSender)) {
                    stringList.addAll(subTabCompleter.getSuggestedNames());
                }
            }
        } else if (args.length > 1) {
            GravesSubTabCompleter subTabCompleter = subTabCompletersByAlias.get(args[0].toLowerCase(Locale.ROOT));
            if (subTabCompleter != null) {
                subTabCompleter.tabComplete(commandSender, args, stringList);
            }
        }

        return stringList;
    }
}
