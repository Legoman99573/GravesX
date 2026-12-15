package dev.cwhead.GravesXProxy.velocity.message;

import dev.cwhead.GravesXCommon.MiniMessageTranslator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Turns config/command text into Adventure components.
 */
public final class VelocityMessageFormatter {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    /**
     * Static helper; not instantiated.
     */
    private VelocityMessageFormatter() {}

    /**
     * Converts text to an Adventure chat component.
     *
     * @param text the text, with {@code &} colour codes or MiniMessage tags
     * @param useMiniMessage whether to parse MiniMessage tags (legacy codes are translated too)
     * @return the chat component
     */
    public static Component format(String text, boolean useMiniMessage) {
        if (useMiniMessage) {
            return MINI.deserialize(MiniMessageTranslator.toMiniMessage(text));
        }

        return LEGACY.deserialize(text.replace('&', '§'));
    }
}
