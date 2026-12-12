package com.centricxmc.ultimate.shop;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Quantity selection + confirmation for a buy or a sell. */
public final class QuantityMenu extends Menu {
    public enum Mode { BUY, SELL }

    private final CentricXMCPlugin plugin;
    private final Player viewer;
    private final ShopItem item;
    private final Mode mode;
    private final ShopCategory category;
    private final int returnPage;
    private int amount = 1;

    public QuantityMenu(CentricXMCPlugin plugin, Player viewer, ShopItem item, Mode mode, ShopCategory category, int returnPage) {
        super(Text.mm(Text.fill(plugin.style().root().getString(
                        mode == Mode.BUY ? "shop-quantity.title-buy" : "shop-quantity.title-sell", "{item}"),
                Map.of("item", item.plainName()))),
                plugin.style().root().getInt("shop-quantity.size", 45));
        this.plugin = plugin;
        this.viewer = viewer;
        this.item = item;
        this.mode = mode;
        this.category = category;
        this.returnPage = returnPage;
    }

    private int maxAmount() {
        if (mode == Mode.SELL) {
            return Math.max(1, ShopService.countPlain(viewer, item.material()));
        }
        return Math.max(1, item.maxPurchase());
    }

    private void adjust(int delta) {
        amount = Math.max(1, Math.min(maxAmount(), amount + delta));
        refresh();
    }

    @Override
    protected void build() {
        var style = plugin.style();
        var eco = plugin.economy();
        ConfigurationSection q = style.root().getConfigurationSection("shop-quantity");
        boolean buy = mode == Mode.BUY;
        amount = Math.max(1, Math.min(maxAmount(), amount));
        long unit = buy ? item.buyPrice() : item.sellPrice();
        long total = unit * amount; // bounded: max-purchase <= 100000, price <= 1e9 units

        // preview of the item
        set(q.getInt("preview-slot", 13), Items.icon(item.material(), item.displayName(), null, Math.min(amount, 64)), null);

        // +/- buttons
        for (Map<?, ?> raw : q.getMapList("adjust-buttons")) {
            Object slotObj = raw.get("slot");
            Object deltaObj = raw.get("delta");
            Material m = Items.material(String.valueOf(raw.get("material")));
            if (!(slotObj instanceof Number slot) || !(deltaObj instanceof Number delta) || m == null) {
                continue; // malformed entry in menus.yml is ignored
            }
            int d = delta.intValue();
            set(slot.intValue(), Items.icon(m, String.valueOf(raw.get("name")), null, 1), (p, click) -> {
                plugin.sounds().play(p, "menu-click");
                adjust(d);
            });
        }

        // info
        Map<String, String> ph = Map.of(
                "amount", String.valueOf(amount),
                "total", eco.format(total),
                "balance", eco.format(eco.cachedBalance(viewer.getUniqueId()).orElse(0L)),
                "owned", String.valueOf(ShopService.countPlain(viewer, item.material())));
        List<String> infoLore = new ArrayList<>();
        for (String line : q.getStringList(buy ? "info-lore-buy" : "info-lore-sell")) {
            infoLore.add(Text.fill(line, ph));
        }
        Material infoMat = Items.material(q.getString("info-material", "PAPER"));
        set(q.getInt("info-slot", 22), Items.icon(infoMat == null ? Material.PAPER : infoMat,
                Text.fill(q.getString(buy ? "info-name-buy" : "info-name-sell", "{amount}"), ph), infoLore, 1), null);

        // max button
        ConfigurationSection mb = q.getConfigurationSection("max-button");
        set(q.getInt("max-slot", 31), style.fromSection(mb, ph, buy ? "name-buy" : "name-sell", buy ? "lore-buy" : "lore-sell"),
                (p, click) -> {
                    plugin.sounds().play(p, "menu-click");
                    if (buy) {
                        long balance = eco.cachedBalance(p.getUniqueId()).orElse(0L);
                        int affordable = item.buyPrice() <= 0 ? 1 : (int) Math.min(Integer.MAX_VALUE, balance / item.buyPrice());
                        int space = ShopService.freeSpace(p, item.material());
                        amount = Math.max(1, Math.min(Math.min(item.maxPurchase(), affordable), space));
                    } else {
                        amount = maxAmount();
                    }
                    refresh();
                });

        // confirm / cancel
        set(q.getInt("confirm-slot", 40),
                style.fromSection(q.getConfigurationSection("confirm"), ph, buy ? "name-buy" : "name-sell", "lore"),
                (p, click) -> {
                    plugin.sounds().play(p, "menu-click");
                    Runnable after = this::refreshIfStillOpen;
                    if (buy) {
                        plugin.shopService().buy(p, item, amount, after);
                    } else {
                        plugin.shopService().sell(p, item, amount, after);
                    }
                });
        set(q.getInt("cancel-slot", 36), style.fromSection(q.getConfigurationSection("cancel"), ph, "name", "lore"),
                (p, click) -> {
                    plugin.sounds().play(p, "menu-click");
                    new ShopCategoryMenu(plugin, p, category, returnPage).open(p);
                });
        fillEmpty(style.filler());
    }

    /** After a purchase/sale finished: update balances/amounts if this menu is still the open one. */
    private void refreshIfStillOpen() {
        if (viewer.isOnline() && viewer.getOpenInventory().getTopInventory().getHolder(false) == this) {
            refresh();
        }
    }
}
