package dev.cwhead.GravesXProxy.command;

import dev.cwhead.GravesXProxy.ProxyCore;
import dev.cwhead.GravesXProxy.platform.ProxyPlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;


/**
 * Implements /gravesproxy (status, reload, forget) for both proxy platforms.
 */
public final class ProxyAdminCommand {
    private final ProxyCore core;
    private final ProxyPlatform platform;

    /**
     * Creates the handler for {@code /gravesproxy}.
     *
     * @param core the shared proxy logic the subcommands act on
     * @param platform the proxy platform, used for the server list
     */
    public ProxyAdminCommand(ProxyCore core, ProxyPlatform platform) {
        this.core = core;
        this.platform = platform;
    }

    /**
     * Runs {@code /gravesproxy}: {@code reload} reloads the config, {@code forget <server>} drops a server's
     * detection and graves, anything else shows the status.
     *
     * @param admin whether the sender has the {@code gravesx.proxy.admin} permission; others only get an error
     * @param args the command arguments, without the command name
     * @return the lines to send to the sender, with {@code &} colour codes
     */
    public List<String> run(boolean admin, String[] args) {
        List<String> out = new ArrayList<>();
        if (!admin) {
            out.add("&cYou do not have permission.");
            return out;
        }

        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                core.reload();
                out.add("&aGravesX proxy config reloaded.");
            }
            case "forget" -> {
                if (args.length < 2) {
                    out.add("&c/gravesproxy forget <server>");
                } else {
                    core.forgetServer(args[1]);
                    out.add("&aForgot GravesX detection and grave data for &f" + args[1] + "&a.");
                }
            }
            default -> status(out);
        }
        return out;
    }

    /**
     * Adds the status lines: every proxy server with its GravesX state, where graves are stored, the network
     * key fingerprint and the command usage.
     *
     * @param out the list the lines are added to
     */
    private void status(List<String> out) {
        out.add("&c☠ &8» &cGravesX Proxy &8- &7servers");
        List<String> names = new ArrayList<>(platform.serverNames());
        names.sort(String.CASE_INSENSITIVE_ORDER);

        for (String s : names) {
            String status;
            if (core.isExcluded(s)) {
                status = "&8excluded";
            } else if (core.registry().isInstalled(s)) {
                status = "&aGravesX detected";
            } else {
                status = core.config().ignoreWithoutGravesX() ? "&7ignored (no GravesX)" : "&7GravesX not detected";
            }

            out.add("&f" + s + " &8- " + status);
        }

        out.add("&7Graves stored in: &f" + core.storeDescription());
        String fingerprint = core.keyFingerprint();
        out.add(fingerprint == null ? "&cNetwork key: not loaded (see console)" : "&7Network key fingerprint: &f" + fingerprint + " &8(compare with each server's startup log)");
        out.add("&7/gravesproxy reload | forget <server>");
    }

    /**
     * Suggests subcommands, and server names after {@code forget}.
     *
     * @param args the arguments typed so far
     * @return the suggestions that start with the last argument
     */
    public List<String> tabComplete(String[] args) {
        List<String> result = new ArrayList<>();

        if (args.length <= 1) {
            result.addAll(List.of("status", "reload", "forget"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("forget")) {
            result.addAll(platform.serverNames());
        }

        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        result.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return result;
    }
}
