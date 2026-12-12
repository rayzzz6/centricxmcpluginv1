package com.centricxmc.ultimate.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

public final class Items {
    private Items() {}

    /** Valid, non-legacy, obtainable item material or null. */
    public static Material material(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Material m = Material.matchMaterial(name.trim().toUpperCase(Locale.ROOT));
        if (m == null || m.isLegacy() || !m.isItem() || m.isAir()) {
            return null;
        }
        return m;
    }

    /** "REDSTONE_BLOCK" -> "Redstone Block". */
    public static String prettyName(Material m) {
        StringBuilder sb = new StringBuilder();
        for (String part : m.name().toLowerCase(Locale.ROOT).split("_")) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return sb.toString();
    }

    /**
     * Menu icon. A blank name keeps the normal item name; lore lines are MiniMessage.
     */
    public static ItemStack icon(Material material, String name, List<String> lore, int amount) {
        int safe = Math.max(1, Math.min(amount, material.getMaxStackSize()));
        ItemStack stack = new ItemStack(material, safe);
        stack.editMeta(meta -> {
            if (name != null && !name.isBlank()) {
                meta.displayName(Text.item(name));
            }
            if (lore != null && !lore.isEmpty()) {
                List<net.kyori.adventure.text.Component> lines = new ArrayList<>();
                for (String line : lore) {
                    lines.add(Text.item(line));
                }
                meta.lore(lines);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        });
        return stack;
    }
}
