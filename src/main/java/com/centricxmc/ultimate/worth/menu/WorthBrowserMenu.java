package com.centricxmc.ultimate.worth.menu;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import com.centricxmc.ultimate.worth.Multipliers;
import com.centricxmc.ultimate.worth.WorthTable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/** /worth: paged price list with category filter and sorting. Click an item to send its price in chat. */
public final class WorthBrowserMenu extends Menu {
    public enum Sort {
        CATEGORY, PRICE_HIGH, PRICE_LOW, NAME;

        Sort next() {
            return values()[(ordinal() + 1) % values().length];
        }

        String key() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    private static final int PER_PAGE = 45;

    private final CentricXMCPlugin plugin;
    private final Player viewer;
    private final String categoryId;
    private final Sort sort;
    private final int page;
    private final int pages;

    public static void open(CentricXMCPlugin plugin, Player viewer, String categoryId, Sort sort, int page) {
        new WorthBrowserMenu(plugin, viewer, categoryId, sort, page).open(viewer);
    }

    private WorthBrowserMenu(CentricXMCPlugin plugin, Player viewer, String categoryId, Sort sort, int page) {
        super(Text.mm(title(plugin, categoryId, sort, page)), 54);
        this.plugin = plugin;
        this.viewer = viewer;
        this.categoryId = effectiveCategory(plugin, categoryId);
        this.sort = sort;
        int total = entries(plugin, categoryId, sort).size();
        this.pages = Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        this.page = Math.max(1, Math.min(page, pages));
    }

    private static String effectiveCategory(CentricXMCPlugin plugin, String id) {
        return id != null && plugin.worth().table().category(id) != null ? id : null;
    }

    private static List<WorthTable.Entry> entries(CentricXMCPlugin plugin, String categoryId, Sort sort) {
        WorthTable table = plugin.worth().table();
        String cat = effectiveCategory(plugin, categoryId);
        List<WorthTable.Entry> list = cat == null ? table.all() : table.inCategory(cat);
        switch (sort) {
            case PRICE_HIGH -> list.sort(Comparator.comparingLong(WorthTable.Entry::cents).reversed()
                    .thenComparing(WorthTable.Entry::material));
            case PRICE_LOW -> list.sort(Comparator.comparingLong(WorthTable.Entry::cents)
                    .thenComparing(WorthTable.Entry::material));
            case NAME -> list.sort(Comparator.comparing(WorthTable.Entry::material));
            default -> { /* file order = category order */ }
        }
        return list;
    }

    private static String title(CentricXMCPlugin plugin, String categoryId, Sort sort, int page) {
        int total = entries(plugin, categoryId, sort).size();
        int pages = Math.max(1, (total + PER_PAGE - 1) / PER_PAGE);
        int shown = Math.max(1, Math.min(page, pages));
        return Text.fill(plugin.style().root().getString("worth-browser.title", "<dark_gray>Item Prices"),
                Map.of("page", String.valueOf(shown), "pages", String.valueOf(pages)));
    }

    @Override
    protected void build() {
        var style = plugin.style();
        var eco = plugin.economy();
        var service = plugin.sellService();
        WorthTable table = plugin.worth().table();
        ConfigurationSection cfg = style.root().getConfigurationSection("worth-browser");
        List<WorthTable.Entry> all = entries(plugin, categoryId, sort);
        int from = (page - 1) * PER_PAGE;
        for (int i = 0; i < PER_PAGE && from + i < all.size(); i++) {
            WorthTable.Entry e = all.get(from + i);
            Material m = Material.matchMaterial(e.material());
            if (m == null) {
                continue;
            }
            WorthTable.Category cat = table.category(e.category());
            int milli = service.multiplierFor(viewer, e.category());
            int stack = m.getMaxStackSize();
            Map<String, String> ph = Map.of(
                    "item", Items.prettyName(m),
                    "category", cat == null ? e.category() : Text.strip(cat.displayName()),
                    "base", eco.format(e.cents()),
                    "price", eco.format(Multipliers.payout(e.cents(), 1, milli)),
                    "multiplier", Multipliers.format(milli),
                    "stack_size", String.valueOf(stack),
                    "stack_price", eco.format(Multipliers.payout(e.cents(), stack, milli)));
            List<String> lore = new ArrayList<>();
            for (String line : cfg.getStringList("entry-lore")) {
                lore.add(Text.fill(line, ph));
            }
            ItemStack icon = Items.icon(m, "", lore, 1);
            set(i, icon, (p, click) -> {
                plugin.sounds().play(p, "menu-click");
                plugin.messages().send(p, "worth.line", "item", ph.get("item"), "price", ph.get("price"),
                        "base", ph.get("base"), "multiplier", ph.get("multiplier"));
            });
        }

        String catName = categoryId == null ? cfg.getString("all-categories", "All items")
                : Text.strip(table.category(categoryId).displayName());
        set(47, style.fromSection(cfg.getConfigurationSection("category-button"), Map.of("category", catName), "name", "lore"),
                (p, click) -> {
                    plugin.sounds().play(p, "menu-click");
                    open(plugin, p, cycleCategory(click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT), sort, 1);
                });
        String sortName = cfg.getString("sort-names." + sort.key(), sort.name());
        set(51, style.fromSection(cfg.getConfigurationSection("sort-button"), Map.of("sort", sortName), "name", "lore"),
                (p, click) -> {
                    plugin.sounds().play(p, "menu-click");
                    open(plugin, p, categoryId, sort.next(), 1);
                });
        Map<String, String> pageInfo = Map.of("page", String.valueOf(page), "pages", String.valueOf(pages));
        if (page > 1) {
            set(45, style.button("previous-page", Map.of("page", String.valueOf(page - 1), "pages", String.valueOf(pages))),
                    (p, click) -> {
                        plugin.sounds().play(p, "menu-click");
                        open(plugin, p, categoryId, sort, page - 1);
                    });
        }
        if (page < pages) {
            set(53, style.button("next-page", Map.of("page", String.valueOf(page + 1), "pages", String.valueOf(pages))),
                    (p, click) -> {
                        plugin.sounds().play(p, "menu-click");
                        open(plugin, p, categoryId, sort, page + 1);
                    });
        }
        set(49, style.button("close", pageInfo), (p, click) -> p.closeInventory());
        fillEmpty(style.filler());
    }

    /** null (= all items) -> first category -> ... -> last category -> null. */
    private String cycleCategory(boolean backwards) {
        List<WorthTable.Category> cats = plugin.worth().table().categories();
        if (cats.isEmpty()) {
            return null;
        }
        int index = -1;
        for (int i = 0; i < cats.size(); i++) {
            if (cats.get(i).id().equals(categoryId)) {
                index = i;
            }
        }
        int next = backwards ? index - 1 : index + 1;
        if (backwards && index == -1) {
            next = cats.size() - 1;
        }
        return next < 0 || next >= cats.size() ? null : cats.get(next).id();
    }
}
