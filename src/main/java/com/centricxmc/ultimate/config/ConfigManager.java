package com.centricxmc.ultimate.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Loads the YAML files. Missing files are copied from the jar; missing KEYS fall back to the jar's
 * defaults (so updating the plugin never breaks an older config). A reload parses everything first
 * and only swaps in the new data when every file is readable.
 */
public final class ConfigManager {
    public static final List<String> FILES = List.of(
            "config.yml", "database.yml", "messages.yml", "economy.yml", "shop.yml", "menus.yml", "sounds.yml", "spawn.yml",
            "worth.yml", "sell.yml");

    private final JavaPlugin plugin;
    private volatile Map<String, YamlConfiguration> files = Map.of();

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /** Reads every file from disk (creating missing ones) without applying anything. */
    public Map<String, YamlConfiguration> loadFresh() throws ConfigException {
        Map<String, YamlConfiguration> fresh = new HashMap<>();
        for (String name : FILES) {
            File file = new File(plugin.getDataFolder(), name);
            if (!file.exists()) {
                plugin.saveResource(name, false);
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.options().parseComments(true);
            try {
                yaml.load(file);
            } catch (IOException | InvalidConfigurationException e) {
                throw new ConfigException(name + " could not be read: " + e.getMessage(), e);
            }
            try (InputStream in = plugin.getResource(name)) {
                if (in != null) {
                    yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
                }
            } catch (IOException e) {
                throw new ConfigException("Bundled defaults for " + name + " could not be read", e);
            }
            fresh.put(name, yaml);
        }
        return fresh;
    }

    public void use(Map<String, YamlConfiguration> fresh) {
        this.files = Map.copyOf(fresh);
    }

    public YamlConfiguration get(String name) {
        YamlConfiguration y = files.get(name);
        if (y == null) {
            throw new IllegalStateException("Config not loaded: " + name);
        }
        return y;
    }

    /** Writes a file back to disk (comments are preserved by Paper's YAML implementation). */
    public void save(String name) throws IOException {
        get(name).save(new File(plugin.getDataFolder(), name));
    }
}
