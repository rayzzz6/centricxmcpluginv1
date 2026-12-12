package com.centricxmc.ultimate.menu;

import com.centricxmc.ultimate.config.ConfigManager;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

/** Reads the shared look (filler, buttons) from menus.yml so every menu matches. */
public final class MenuStyle {
    private final ConfigManager configs;

    public MenuStyle(ConfigManager configs) {
        this.configs = configs;
    }

    public ConfigurationSection root() {
        return configs.get("menus.yml");
    }

    public ItemStack filler() {
        Material m = Items.material(root().getString("filler.material", "BLACK_STAINED_GLASS_PANE"));
        if (m == null) {
            return null;
        }
        return Items.icon(m, root().getString("filler.name", " "), null, 1);
    }

    /** A named button from {@code buttons.<key>} with {placeholders} replaced. */
    public ItemStack button(String key, Map<String, String> placeholders) {
        ConfigurationSection s = root().getConfigurationSection("buttons." + key);
        if (s == null) {
            return Items.icon(Material.BARRIER, "<red>Missing button: " + key, null, 1);
        }
        return fromSection(s, placeholders, "name", "lore");
    }

    public ItemStack fromSection(ConfigurationSection s, Map<String, String> placeholders, String nameKey, String loreKey) {
        Material m = Items.material(s.getString("material", "STONE"));
        if (m == null) {
            m = Material.BARRIER;
        }
        List<String> lore = new ArrayList<>();
        for (String line : s.getStringList(loreKey)) {
            lore.add(Text.fill(line, placeholders));
        }
        return Items.icon(m, Text.fill(s.getString(nameKey, ""), placeholders), lore, 1);
    }
}
