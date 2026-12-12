package com.centricxmc.ultimate.shop;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** The shop's front page: one icon per category. */
public final class ShopMainMenu extends Menu {
    private final CentricXMCPlugin plugin;
    private final Player viewer;

    public ShopMainMenu(CentricXMCPlugin plugin, Player viewer) {
        super(Text.mm(plugin.style().root().getString("shop-main.title", "<dark_gray>Shop")),
                plugin.style().root().getInt("shop-main.size", 27));
        this.plugin = plugin;
        this.viewer = viewer;
    }

    @Override
    protected void build() {
        var shop = plugin.shopManager();
        var service = plugin.shopService();
        var style = plugin.style();
        for (ShopCategory cat : shop.categories()) {
            boolean allowed = service.mayUse(viewer, cat);
            List<String> lore = new ArrayList<>(cat.lore());
            if (!allowed) {
                lore.add("");
                lore.add(style.root().getString("shop-main.locked-lore", "<red>Locked"));
            }
            ItemStack icon = Items.icon(cat.material(), cat.displayName(), lore, 1);
            set(cat.slot(), icon, (p, click) -> {
                if (!service.mayUse(p, cat)) {
                    plugin.messages().send(p, "shop.category-no-permission");
                    plugin.sounds().play(p, "menu-error");
                    return;
                }
                plugin.sounds().play(p, "menu-click");
                new ShopCategoryMenu(plugin, p, cat, 1).open(p);
            });
        }
        int closeSlot = style.root().getInt("shop-main.close-slot", size() - 5);
        set(closeSlot, style.button("close", Map.of()), (p, click) -> {
            plugin.sounds().play(p, "menu-close");
            p.closeInventory();
        });
        fillEmpty(style.filler());
    }

    @Override
    public void open(Player player) {
        plugin.sounds().play(player, "menu-open");
        super.open(player);
    }
}
