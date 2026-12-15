package dev.cwhead.GravesXProxy.bungee.message;

import dev.cwhead.GravesXCommon.MiniMessageTranslator;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * Turns config/command text into BungeeCord components (MiniMessage subset or legacy '&' codes).
 */
public final class BungeeMessageFormatter {
    /**
     * Static helper; not instantiated.
     */
    private BungeeMessageFormatter() {}

    /**
     * Converts text to BungeeCord chat components.
     *
     * @param text the text, with {@code &} colour codes or MiniMessage tags
     * @param useMiniMessage whether to translate the supported MiniMessage tags first
     * @return the chat components
     */
    public static BaseComponent[] format(String text, boolean useMiniMessage) {
        String legacy = useMiniMessage ? MiniMessageTranslator.toLegacy(text) : text;

        return TextComponent.fromLegacyText(legacy.replace('&', '§'));
    }
}
