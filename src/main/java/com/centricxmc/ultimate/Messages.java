package com.centricxmc.ultimate;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Sends messages from messages.yml. Values passed as placeholders are inserted as plain text,
 * so a player name or note can never inject formatting.
 */
public final class Messages {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private volatile YamlConfiguration config;

    public void load(YamlConfiguration config) {
        this.config = config;
    }

    /** @param kv alternating placeholder name and value: "player", "Steve", "amount", "$5" */
    public Component get(String key, String... kv) {
        YamlConfiguration c = config;
        String raw = c == null ? null : c.getString(key);
        if (raw == null) {
            return MM.deserialize("<red>Missing message: " + key);
        }
        List<TagResolver> resolvers = new ArrayList<>();
        resolvers.add(Placeholder.parsed("prefix", c.getString("prefix", "")));
        for (int i = 0; i + 1 < kv.length; i += 2) {
            resolvers.add(Placeholder.unparsed(kv[i], kv[i + 1]));
        }
        return MM.deserialize(raw, TagResolver.resolver(resolvers));
    }

    public void send(CommandSender to, String key, String... kv) {
        to.sendMessage(get(key, kv));
    }
}
