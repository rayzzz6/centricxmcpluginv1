package com.centricxmc.ultimate;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** Plays the sounds defined in sounds.yml. Unknown/invalid entries are ignored quietly. */
public final class SoundService {
    private volatile YamlConfiguration config;

    public void load(YamlConfiguration config) {
        this.config = config;
    }

    public void play(Player player, String event) {
        YamlConfiguration c = config;
        if (c == null) {
            return;
        }
        ConfigurationSection s = c.getConfigurationSection("sounds." + event);
        if (s == null || !s.getBoolean("enabled", true)) {
            return;
        }
        try {
            Key key = Key.key(s.getString("sound", ""));
            player.playSound(Sound.sound(key, Sound.Source.MASTER,
                    (float) s.getDouble("volume", 1.0), (float) s.getDouble("pitch", 1.0)));
        } catch (RuntimeException ignored) {
            // malformed key in config: no sound
        }
    }
}
