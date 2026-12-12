package com.centricxmc.ultimate.shop;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/** One category, one page. Every category (including REDSTONE) uses exactly this menu. */
public final class ShopCategoryMenu extends Menu {
    private final CentricXMCPlugin plugin;
    private final Player viewer;
    private final ShopCategory category;
    private final int page;

    public ShopCategoryMenu(CentricXMCPlugin plugin, Player viewer, ShopCategory category, int page) {
        super(Text.mm(category.title()), category.size());
        this.plugin = plugin;
        this.viewer = viewer;
        this.category = category;
        this.page = Math.max(1, Math.min(page, category.pages()));
    }

    @Override
    protected void build() {
        var style = plugin.style();
        var service = plugin.shopService();
        var eco = plugin.economy();
        ConfigurationSection info = style.root().getConfigurationSection("shop-category.info");

        for (ShopItem item : category.itemsOnPage(page)) {
            List<String> lore = new ArrayList<>(item.lore());
            lore.add("");
            boolean allowed = service.mayUse(viewer, item);
            if (item.buyable()) {
                lore.add(Text.fill(info.getString("buy-line", ""), Map.of("buy", eco.format(item.buyPrice()))));
            }
            if (item.sellable()) {
                lore.add(Text.fill(info.getString("sell-line", ""), Map.of("sell", eco.format(item.sellPrice()))));
            }
            if (item.buyable()) {
                lore.add(Text.fill(info.getString("max-line", ""), Map.of("max", String.valueOf(item.maxPurchase()))));
            }
            if (!allowed) {
                lore.add(info.getString("locked-line", "<red>Locked"));
            }
            ItemStack icon = Items.icon(item.material(), item.displayName(), lore, 1);
            set(item.slot(), icon, (p, click) -> onItemClick(p, click, item));
        }

        int lastRow = size() - 9;
        int pages = category.pages();
        Map<String, String> pageInfo = Map.of("page", String.valueOf(page), "pages", String.valueOf(pages));
        if (page > 1) {
            set(lastRow + style.root().getInt("shop-category.previous-page-offset", 0),
                    style.button("previous-page", Map.of("page", String.valueOf(page - 1), "pages", String.valueOf(pages))),
                    (p, click) -> {
                        plugin.sounds().play(p, "menu-click");
                        new ShopCategoryMenu(plugin, p, category, page - 1).open(p);
                    });
        }
        if (page < pages) {
            set(lastRow + style.root().getInt("shop-category.next-page-offset", 8),
                    style.button("next-page", Map.of("page", String.valueOf(page + 1), "pages", String.valueOf(pages))),
                    (p, click) -> {
                        plugin.sounds().play(p, "menu-click");
                        new ShopCategoryMenu(plugin, p, category, page + 1).open(p);
                    });
        }
        set(lastRow + style.root().getInt("shop-category.back-offset", 4), style.button("back", pageInfo), (p, click) -> {
            plugin.sounds().play(p, "menu-click");
            new ShopMainMenu(plugin, p).open(p);
        });
        fillEmpty(style.filler());
    }

    private void onItemClick(Player p, ClickType click, ShopItem item) {
        var msg = plugin.messages();
        if (!plugin.shopService().mayUse(p, item)) {
            msg.send(p, "shop.item-no-permission");
            plugin.sounds().play(p, "menu-error");
            return;
        }
        boolean sell = click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT;
        if (sell) {
            if (!item.sellable()) {
                msg.send(p, "shop.item-not-sellable");
                plugin.sounds().play(p, "menu-error");
                return;
            }
            if (ShopService.countPlain(p, item.material()) < 1) {
                msg.send(p, "shop.not-enough-items", "amount", "1", "item", item.plainName());
                plugin.sounds().play(p, "menu-error");
                return;
            }
        } else if (!item.buyable()) {
            msg.send(p, "shop.item-not-for-sale");
            plugin.sounds().play(p, "menu-error");
            return;
        }
        plugin.sounds().play(p, "menu-click");
        new QuantityMenu(plugin, p, item, sell ? QuantityMenu.Mode.SELL : QuantityMenu.Mode.BUY, category, page).open(p);
    }
}
