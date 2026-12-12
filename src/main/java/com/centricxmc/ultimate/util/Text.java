package com.centricxmc.ultimate.util;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

public final class Text {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Text() {}

    public static Component mm(String input) {
        return MM.deserialize(input == null ? "" : input);
    }

    /** MiniMessage component without the default italic used by item names/lore. */
    public static Component item(String input) {
        return mm(input).decoration(TextDecoration.ITALIC, false);
    }

    public static String strip(String input) {
        return MM.stripTags(input == null ? "" : input);
    }

    /** Replaces {key} placeholders (config-side placeholders) in a template. */
    public static String fill(String template, Map<String, String> values) {
        String out = template;
        for (Map.Entry<String, String> e : values.entrySet()) {
            out = out.replace("{" + e.getKey() + "}", e.getValue());
        }
        return out;
    }
}
