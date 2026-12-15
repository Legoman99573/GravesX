package dev.cwhead.GravesXProxy.velocity.command;

import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.ProxyServer;
import dev.cwhead.GravesXProxy.ProxyCore;
import dev.cwhead.GravesXProxy.velocity.platform.VelocityPlatform;

import java.util.List;

/**
 *  Creates gravesproxy command
 */
public final class VelocityAdminCommand implements SimpleCommand {
    private static final String PERMISSION = "gravesx.proxy.admin";

    private final ProxyCore core;
    private final VelocityPlatform platform;

    /**
     * Creates the command.
     *
     * @param core the shared proxy logic that runs the command
     * @param platform formats the result lines
     */
    private VelocityAdminCommand(ProxyCore core, VelocityPlatform platform) {
        this.core = core;
        this.platform = platform;
    }

    /**
     * Registers {@code /gravesproxy} (alias {@code gxproxy}) with Velocity.
     *
     * @param plugin the GravesX Velocity plugin instance
     * @param proxy the Velocity proxy
     * @param core the shared proxy logic
     * @param platform formats the result lines
     */
    public static void register(Object plugin, ProxyServer proxy, ProxyCore core, VelocityPlatform platform) {
        CommandMeta meta = proxy.getCommandManager().metaBuilder("gravesproxy").aliases("gxproxy").plugin(plugin).build();

        proxy.getCommandManager().register(meta, new VelocityAdminCommand(core, platform));
    }

    /**
     * Runs {@code /gravesproxy} and sends the result lines to the sender.
     *
     * @param invocation who ran the command, and its arguments
     */
    @Override
    public void execute(Invocation invocation) {
        boolean admin = invocation.source().hasPermission(PERMISSION);
        for (String line : core.command(admin, invocation.arguments())) {
            invocation.source().sendMessage(platform.format(line));
        }
    }

    /**
     * Suggests completions for admins.
     *
     * @param invocation who is typing, and the arguments so far
     * @return the suggestions, or none if the sender is not an admin
     */
    @Override
    public List<String> suggest(Invocation invocation) {
        return invocation.source().hasPermission(PERMISSION) ? core.tabComplete(invocation.arguments()) : List.of();
    }

    /**
     * Checks whether the sender may use the command.
     *
     * @param invocation who is running the command
     * @return true if the sender has {@code gravesx.proxy.admin}
     */
    @Override
    public boolean hasPermission(Invocation invocation) {
        return invocation.source().hasPermission(PERMISSION);
    }
}
