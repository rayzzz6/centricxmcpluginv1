package com.centricxmc.ultimate.worth;

import com.centricxmc.ultimate.config.ValidationReport;
import com.centricxmc.ultimate.economy.Money;
import com.centricxmc.ultimate.shop.ShopCategory;
import com.centricxmc.ultimate.shop.ShopItem;
import com.centricxmc.ultimate.util.Items;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Parses and validates worth.yml and sell.yml. Bad entries are skipped and reported as errors, so a reload with
 * problems is refused by the plugin and the previous values stay active.
 */
public final class WorthLoader {
    private static final String WORTH = "worth.yml";
    private static final String SELL = "sell.yml";
    private static final BigDecimal MAX_PRICE = BigDecimal.valueOf(1_000_000_000L);

    private WorthLoader() {}

    // ------------------------------------------------------------------ worth.yml

    public static WorthTable parseWorth(YamlConfiguration y, ValidationReport r) {
        ConfigurationSection cats = y.getConfigurationSection("categories");
        if (cats == null) {
            r.error(WORTH, "categories", "section is missing");
            return WorthTable.empty();
        }
        List<WorthTable.Category> categories = new ArrayList<>();
        Map<String, WorthTable.Entry> entries = new LinkedHashMap<>();
        for (String rawId : cats.getKeys(false)) {
            String id = rawId.toLowerCase(Locale.ROOT);
            String cp = "categories." + rawId;
            ConfigurationSection c = cats.getConfigurationSection(rawId);
            if (c == null) {
                r.error(WORTH, cp, "must be a section - category skipped");
                continue;
            }
            if (!id.matches("[a-z0-9_-]{1,32}")) {
                r.error(WORTH, cp, "category ids may only use a-z, 0-9, '-' and '_' (max 32 characters) - category skipped");
                continue;
            }
            if (categories.stream().anyMatch(x -> x.id().equals(id))) {
                r.error(WORTH, cp, "duplicate category id '" + id + "' - category skipped");
                continue;
            }
            Material icon = Items.material(c.getString("icon", "PAPER"));
            if (icon == null) {
                r.warn(WORTH, cp + ".icon", "unknown material '" + c.getString("icon") + "' - using PAPER");
                icon = Material.PAPER;
            }
            categories.add(new WorthTable.Category(id, c.getString("display-name", id), icon.name()));
            ConfigurationSection prices = c.getConfigurationSection("prices");
            if (prices == null) {
                r.warn(WORTH, cp + ".prices", "category has no prices");
                continue;
            }
            for (String key : prices.getKeys(false)) {
                String pp = cp + ".prices." + key;
                Material m = Items.material(key);
                if (m == null) {
                    r.error(WORTH, pp, "unknown item material '" + key + "' - entry skipped");
                    continue;
                }
                BigDecimal v;
                try {
                    v = new BigDecimal(String.valueOf(prices.get(key)).trim());
                } catch (NumberFormatException e) {
                    r.error(WORTH, pp, "invalid price '" + prices.get(key) + "' - entry skipped");
                    continue;
                }
                if (v.signum() < 0 || v.compareTo(MAX_PRICE) > 0) {
                    r.error(WORTH, pp, "price must be between 0 and 1000000000 - entry skipped");
                    continue;
                }
                long cents;
                try {
                    cents = Money.fromUnits(v);
                } catch (ArithmeticException | NumberFormatException e) {
                    r.error(WORTH, pp, "invalid price '" + prices.get(key) + "' - entry skipped");
                    continue;
                }
                if (cents <= 0) {
                    continue; // 0 (or rounds to 0) = deliberately unsellable
                }
                WorthTable.Entry existing = entries.get(m.name());
                if (existing != null) {
                    r.error(WORTH, pp, m.name() + " is already priced in category '" + existing.category() + "' - entry skipped");
                    continue;
                }
                entries.put(m.name(), new WorthTable.Entry(m.name(), id, cents));
            }
        }
        if (entries.isEmpty()) {
            r.warn(WORTH, "categories", "no sellable items are defined - /sell will not accept anything");
        }
        return new WorthTable(categories, entries);
    }

    // ------------------------------------------------------------------ sell.yml

    public static SellSettings parseSell(YamlConfiguration y, WorthTable table, ValidationReport r) {
        SellSettings.Mode mode = switch (y.getString("mode", "confirm").toLowerCase(Locale.ROOT)) {
            case "confirm" -> SellSettings.Mode.CONFIRM;
            case "close" -> SellSettings.Mode.CLOSE;
            default -> {
                r.warn(SELL, "mode", "must be 'confirm' or 'close' - using confirm");
                yield SellSettings.Mode.CONFIRM;
            }
        };
        Set<String> excluded = new HashSet<>();
        for (String name : y.getStringList("sell-all.excluded-materials")) {
            Material m = Items.material(name);
            if (m == null) {
                r.warn(SELL, "sell-all.excluded-materials", "unknown material '" + name + "' - ignored");
            } else {
                excluded.add(m.name());
            }
        }
        SellSettings.ShopSync sync = switch (y.getString("shop-sync", "warn").toLowerCase(Locale.ROOT)) {
            case "warn" -> SellSettings.ShopSync.WARN;
            case "use-worth" -> SellSettings.ShopSync.USE_WORTH;
            default -> {
                r.warn(SELL, "shop-sync", "must be 'warn' or 'use-worth' - using warn");
                yield SellSettings.ShopSync.WARN;
            }
        };
        int pageSize = y.getInt("history.page-size", 45);
        if (pageSize < 1 || pageSize > 45) {
            r.warn(SELL, "history.page-size", "must be 1-45 - using 45");
            pageSize = 45;
        }
        int top = y.getInt("top.entries", 10);
        if (top < 1 || top > 50) {
            r.warn(SELL, "top.entries", "must be 1-50 - using 10");
            top = 10;
        }
        return new SellSettings(mode, y.getBoolean("sell-all.confirm", true), y.getBoolean("sell-all.include-hotbar", true),
                Set.copyOf(excluded), y.getBoolean("sell-hand.allow-all-argument", true), parseMultipliers(y, table, r),
                sync, pageSize, top);
    }

    private static Multipliers parseMultipliers(YamlConfiguration y, WorthTable table, ValidationReport r) {
        Integer def = milli(y.get("multipliers.default", 1.0), 100, 1_000_000);
        if (def == null) {
            r.error(SELL, "multipliers.default", "must be a number between 0.1 and 1000");
            def = 1000;
        }
        Integer max = milli(y.get("multipliers.max", 5.0), 100, 1_000_000);
        if (max == null) {
            r.error(SELL, "multipliers.max", "must be a number between 0.1 and 1000");
            max = Math.max(def, 5000);
        }
        if (max < def) {
            r.warn(SELL, "multipliers.max", "is lower than the default multiplier - using the default as the maximum");
            max = def;
        }
        List<Multipliers.Rank> ranks = new ArrayList<>();
        ConfigurationSection rs = y.getConfigurationSection("multipliers.ranks");
        if (rs != null) {
            Set<String> perms = new HashSet<>();
            for (String id : rs.getKeys(false)) {
                String p = "multipliers.ranks." + id;
                ConfigurationSection s = rs.getConfigurationSection(id);
                if (s == null) {
                    r.error(SELL, p, "must be a section - rank skipped");
                    continue;
                }
                String perm = s.getString("permission", "").trim();
                if (perm.isEmpty()) {
                    r.error(SELL, p + ".permission", "is required - rank skipped");
                    continue;
                }
                if (!perms.add(perm)) {
                    r.warn(SELL, p + ".permission", "permission '" + perm + "' is used by more than one rank");
                }
                Integer mm = milli(s.get("multiplier"), 100, 1_000_000);
                if (mm == null) {
                    r.error(SELL, p + ".multiplier", "must be a number between 0.1 and 1000 - rank skipped");
                    continue;
                }
                if (mm > max) {
                    r.warn(SELL, p + ".multiplier", "is above multipliers.max - it will be capped");
                }
                ranks.add(new Multipliers.Rank(id.toLowerCase(Locale.ROOT), perm, mm));
            }
        }
        boolean progress = y.getBoolean("progress.enabled", true);
        List<Multipliers.Tier> tiers = parseTiers(y.getMapList("progress.tiers"), "progress.tiers", r);
        Map<String, List<Multipliers.Tier>> perCategory = new HashMap<>();
        ConfigurationSection cs = y.getConfigurationSection("progress.categories");
        if (cs != null) {
            for (String id : cs.getKeys(false)) {
                String p = "progress.categories." + id;
                if (table.category(id) == null) {
                    r.warn(SELL, p, "category '" + id + "' does not exist in worth.yml");
                }
                perCategory.put(id.toLowerCase(Locale.ROOT), parseTiers(cs.getMapList(id + ".tiers"), p + ".tiers", r));
            }
        }
        return new Multipliers(def, max, ranks, progress, tiers, perCategory);
    }

    private static List<Multipliers.Tier> parseTiers(List<Map<?, ?>> raw, String path, ValidationReport r) {
        List<Multipliers.Tier> out = new ArrayList<>();
        int index = 0;
        for (Map<?, ?> m : raw) {
            String p = path + "[" + index++ + "]";
            try {
                BigDecimal earned = new BigDecimal(String.valueOf(m.get("earned")).trim());
                BigDecimal bonus = new BigDecimal(String.valueOf(m.get("bonus")).trim());
                if (earned.signum() <= 0 || earned.compareTo(MAX_PRICE.multiply(BigDecimal.valueOf(1000))) > 0
                        || bonus.signum() <= 0 || bonus.compareTo(BigDecimal.valueOf(1000)) > 0) {
                    throw new NumberFormatException("range");
                }
                out.add(new Multipliers.Tier(Money.fromUnits(earned),
                        bonus.movePointRight(3).setScale(0, RoundingMode.HALF_UP).intValueExact()));
            } catch (NumberFormatException | ArithmeticException e) {
                r.error(SELL, p, "needs 'earned' (money above 0) and 'bonus' (above 0, e.g. 0.05) - tier skipped");
            }
        }
        return out;
    }

    /** Multiplier value -> thousandths, or null if it is not a number in [minMilli, maxMilli]. */
    private static Integer milli(Object value, int minMilli, int maxMilli) {
        if (value == null) {
            return null;
        }
        try {
            BigDecimal v = new BigDecimal(String.valueOf(value).trim()).movePointRight(3).setScale(0, RoundingMode.HALF_UP);
            int i = v.intValueExact();
            return i < minMilli || i > maxMilli ? null : i;
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ shop consistency

    /**
     * Compares shop sell-prices with worth.yml. In WARN mode only reports; in USE_WORTH mode returns a copy of the
     * shop in which items that have a worth entry are sold for the worth price.
     */
    public static Map<String, ShopCategory> alignShop(Map<String, ShopCategory> shop, WorthTable table,
                                                      SellSettings.ShopSync mode, ValidationReport r) {
        Map<String, ShopCategory> out = new LinkedHashMap<>();
        for (Map.Entry<String, ShopCategory> e : shop.entrySet()) {
            ShopCategory cat = e.getValue();
            List<ShopItem> items = new ArrayList<>();
            for (ShopItem i : cat.items()) {
                ShopItem item = i;
                if (i.enabled() && i.sellEnabled() && i.sellPrice() > 0) {
                    WorthTable.Entry w = table.get(i.material().name());
                    String where = "shop.yml -> categories." + cat.id() + ".items." + i.id();
                    if (w == null) {
                        r.warn("shop.yml", where, "can be sold in the shop but has no price in worth.yml (it cannot be sold with /sell)");
                    } else if (w.cents() != i.sellPrice()) {
                        if (mode == SellSettings.ShopSync.USE_WORTH) {
                            item = new ShopItem(i.categoryId(), i.id(), i.material(), i.displayName(), i.lore(), i.slot(),
                                    i.page(), i.buyPrice(), true, w.cents(), i.maxPurchase(), i.permission(), i.enabled());
                        } else {
                            r.warn("shop.yml", where, "shop sell-price " + Money.formatFull(i.sellPrice(), "")
                                    + " differs from worth.yml price " + Money.formatFull(w.cents(), "")
                                    + " (set shop-sync: use-worth in sell.yml to make the shop follow worth.yml)");
                        }
                    }
                }
                items.add(item);
            }
            out.put(e.getKey(), new ShopCategory(cat.id(), cat.enabled(), cat.displayName(), cat.material(), cat.slot(),
                    cat.lore(), cat.permission(), cat.title(), cat.size(), items));
        }
        return out;
    }
}
