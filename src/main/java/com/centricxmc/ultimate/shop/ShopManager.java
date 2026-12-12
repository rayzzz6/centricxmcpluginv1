package com.centricxmc.ultimate.shop;

import com.centricxmc.ultimate.config.ConfigManager;
import com.centricxmc.ultimate.config.ValidationReport;
import com.centricxmc.ultimate.economy.Money;
import com.centricxmc.ultimate.util.Items;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Holds the validated shop (categories + items) built from shop.yml. Everything the shop shows
 * comes from that file; there are no prices or items in Java code.
 */
public final class ShopManager {
    public enum EditResult { OK, UNKNOWN_TARGET, INVALID_VALUE, SAVE_FAILED }

    public static final List<String> EDIT_FIELDS =
            List.of("buy-price", "sell-price", "sell-enabled", "max-purchase", "enabled", "permission");

    private volatile Map<String, ShopCategory> categories = Map.of();

    /** Parses and validates; bad entries are skipped with an error/warning, never half-loaded. */
    public static Map<String, ShopCategory> parse(YamlConfiguration shop, YamlConfiguration menus, ValidationReport r) {
        final String f = "shop.yml";
        Map<String, ShopCategory> out = new LinkedHashMap<>();
        int mainSize = menus.getInt("shop-main.size", 27);
        int defaultMax = Math.max(1, shop.getInt("settings.default-max-purchase", 2304));
        ConfigurationSection cats = shop.getConfigurationSection("categories");
        if (cats == null) {
            r.error(f, "categories", "section is missing");
            return out;
        }
        Set<Integer> usedMainSlots = new HashSet<>();
        for (String rawId : cats.getKeys(false)) {
            String id = rawId.toLowerCase(Locale.ROOT);
            ConfigurationSection c = cats.getConfigurationSection(rawId);
            String cp = "categories." + rawId;
            if (c == null) {
                r.error(f, cp, "must be a section");
                continue;
            }
            Material icon = Items.material(c.getString("material"));
            if (icon == null) {
                r.error(f, cp + ".material", "unknown item material '" + c.getString("material") + "' - category skipped");
                continue;
            }
            int slot = c.getInt("slot", -1);
            if (slot < 0 || slot >= mainSize) {
                r.error(f, cp + ".slot", "must be 0-" + (mainSize - 1) + " (main shop menu size) - category skipped");
                continue;
            }
            if (c.getBoolean("enabled", true) && !usedMainSlots.add(slot)) {
                r.error(f, cp + ".slot", "slot " + slot + " is already used by another category - category skipped");
                continue;
            }
            int size = c.getInt("menu.size", 54);
            if (size < 18 || size > 54 || size % 9 != 0) {
                r.warn(f, cp + ".menu.size", "must be 18, 27, 36, 45 or 54 - using 54");
                size = 54;
            }
            List<ShopItem> items = new ArrayList<>();
            ConfigurationSection is = c.getConfigurationSection("items");
            if (is != null) {
                Set<String> usedSlots = new HashSet<>();
                for (String itemKey : is.getKeys(false)) {
                    ShopItem item = parseItem(f, id, itemKey, is.getConfigurationSection(itemKey), size, defaultMax, usedSlots, r);
                    if (item != null) {
                        items.add(item);
                    }
                }
            }
            if (c.getBoolean("enabled", true) && items.isEmpty()) {
                r.warn(f, cp + ".items", "category has no usable items");
            }
            out.put(id, new ShopCategory(id, c.getBoolean("enabled", true), c.getString("display-name", rawId),
                    icon, slot, c.getStringList("lore"), c.getString("permission", ""),
                    c.getString("menu.title", "<dark_gray>Shop"), size, List.copyOf(items)));
        }
        return out;
    }

    private static ShopItem parseItem(String f, String catId, String key, ConfigurationSection s, int menuSize,
                                      int defaultMax, Set<String> usedSlots, ValidationReport r) {
        String p = "categories." + catId + ".items." + key;
        if (s == null) {
            r.error(f, p, "must be a section");
            return null;
        }
        Material m = Items.material(s.getString("material"));
        if (m == null) {
            r.error(f, p + ".material", "unknown item material '" + s.getString("material") + "' - item skipped");
            return null;
        }
        int slot = s.getInt("slot", -1);
        int lastRowStart = menuSize - 9;
        if (slot < 0 || slot >= lastRowStart) {
            r.error(f, p + ".slot", "must be 0-" + (lastRowStart - 1) + " (the last row is reserved for navigation) - item skipped");
            return null;
        }
        int page = s.getInt("page", 1);
        if (page < 1 || page > 50) {
            r.error(f, p + ".page", "must be 1-50 - item skipped");
            return null;
        }
        if (s.getBoolean("enabled", true) && !usedSlots.add(page + ":" + slot)) {
            r.error(f, p + ".slot", "slot " + slot + " on page " + page + " is already used - item skipped");
            return null;
        }
        Long buy = price(s, "buy-price", 0, f, p, r);
        Long sell = price(s, "sell-price", 0, f, p, r);
        if (buy == null || sell == null) {
            return null;
        }
        boolean sellEnabled = s.getBoolean("sell-enabled", false);
        if (s.getBoolean("enabled", true) && buy <= 0 && !(sellEnabled && sell > 0)) {
            r.warn(f, p, "has no buy price and no sell price - it can do nothing (item skipped)");
            return null;
        }
        if (sellEnabled && sell <= 0) {
            r.warn(f, p + ".sell-price", "sell-enabled is true but sell-price is 0 - selling disabled for this item");
        }
        if (buy > 0 && sellEnabled && sell > buy) {
            r.warn(f, p, "sell-price is higher than buy-price (players could earn money by buying and selling)");
        }
        int max = s.getInt("max-purchase", defaultMax);
        if (max < 1 || max > 100_000) {
            r.warn(f, p + ".max-purchase", "must be 1-100000 - using " + defaultMax);
            max = defaultMax;
        }
        return new ShopItem(catId, key.toLowerCase(Locale.ROOT), m, s.getString("display-name", ""),
                s.getStringList("lore"), slot, page, buy, sellEnabled, sell, max,
                s.getString("permission", ""), s.getBoolean("enabled", true));
    }

    /** @return hundredths, or null (after reporting an error) if the value is invalid. */
    private static Long price(ConfigurationSection s, String key, long def, String f, String p, ValidationReport r) {
        if (!s.contains(key)) {
            return def;
        }
        try {
            BigDecimal v = new BigDecimal(String.valueOf(s.get(key)).trim());
            if (v.signum() < 0 || v.compareTo(BigDecimal.valueOf(1_000_000_000L)) > 0) {
                throw new NumberFormatException("range");
            }
            return Money.fromUnits(v);
        } catch (NumberFormatException | ArithmeticException e) {
            r.error(f, p + "." + key, "invalid price '" + s.get(key) + "' (0 to 1000000000) - item skipped");
            return null;
        }
    }

    public void apply(Map<String, ShopCategory> parsed) {
        this.categories = Map.copyOf(parsed);
        // Map.copyOf loses ordering; keep a stable, slot-sorted view for menus.
    }

    public Collection<ShopCategory> categories() {
        return categories.values().stream()
                .filter(ShopCategory::enabled)
                .sorted(java.util.Comparator.comparingInt(ShopCategory::slot))
                .toList();
    }

    public Optional<ShopCategory> category(String id) {
        return Optional.ofNullable(categories.get(id.toLowerCase(Locale.ROOT)));
    }

    public int itemCount() {
        return categories.values().stream().mapToInt(c -> c.items().size()).sum();
    }

    public int categoryCount() {
        return (int) categories.values().stream().filter(ShopCategory::enabled).count();
    }

    /**
     * Admin editor: writes one field back to shop.yml and re-parses it. The change is only kept in
     * memory + file if the resulting shop validates.
     */
    public EditResult edit(ConfigManager configs, String categoryId, String itemId, String field, String raw,
                           ValidationReport report) {
        YamlConfiguration shop = configs.get("shop.yml");
        ConfigurationSection cats = shop.getConfigurationSection("categories");
        if (cats == null) {
            return EditResult.UNKNOWN_TARGET;
        }
        String catKey = null;
        for (String k : cats.getKeys(false)) {
            if (k.equalsIgnoreCase(categoryId)) {
                catKey = k;
            }
        }
        if (catKey == null) {
            return EditResult.UNKNOWN_TARGET;
        }
        ConfigurationSection items = cats.getConfigurationSection(catKey + ".items");
        String itemKey = null;
        if (items != null) {
            for (String k : items.getKeys(false)) {
                if (k.equalsIgnoreCase(itemId)) {
                    itemKey = k;
                }
            }
        }
        if (itemKey == null) {
            return EditResult.UNKNOWN_TARGET;
        }
        String path = "categories." + catKey + ".items." + itemKey + "." + field;
        Object value;
        switch (field) {
            case "buy-price", "sell-price" -> {
                var cents = Money.parse(raw);
                if (cents.isEmpty()) {
                    return EditResult.INVALID_VALUE;
                }
                long c = cents.getAsLong();
                value = c % Money.SCALE == 0 ? (Object) (c / Money.SCALE) : (Object) (c / (double) Money.SCALE);
            }
            case "max-purchase" -> {
                try {
                    int v = Integer.parseInt(raw.trim());
                    if (v < 1 || v > 100_000) {
                        return EditResult.INVALID_VALUE;
                    }
                    value = v;
                } catch (NumberFormatException e) {
                    return EditResult.INVALID_VALUE;
                }
            }
            case "sell-enabled", "enabled" -> {
                if (!raw.equalsIgnoreCase("true") && !raw.equalsIgnoreCase("false")) {
                    return EditResult.INVALID_VALUE;
                }
                value = Boolean.parseBoolean(raw);
            }
            case "permission" -> value = raw.equals("-") ? "" : raw;
            default -> {
                return EditResult.INVALID_VALUE;
            }
        }
        Object old = shop.get(path);
        shop.set(path, value);
        Map<String, ShopCategory> parsed = parse(shop, configs.get("menus.yml"), report);
        if (report.hasErrors()) {
            shop.set(path, old); // roll back the in-memory change
            return EditResult.INVALID_VALUE;
        }
        try {
            configs.save("shop.yml");
        } catch (IOException e) {
            shop.set(path, old);
            return EditResult.SAVE_FAILED;
        }
        apply(parsed);
        return EditResult.OK;
    }
}
