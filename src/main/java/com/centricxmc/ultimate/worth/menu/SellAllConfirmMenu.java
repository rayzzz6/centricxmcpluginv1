package com.centricxmc.ultimate.worth.menu;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import com.centricxmc.ultimate.worth.Multipliers;
import com.centricxmc.ultimate.worth.SellRepository.SellLine;
import com.centricxmc.ultimate.worth.SellService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shows what /sellall would pay and asks for confirmation. The sale re-scans the inventory when confirmed. */
public final class SellAllConfirmMenu extends Menu {
    private static final int MAX_LINES = 10;

    private final CentricXMCPlugin plugin;
    private final SellService.Plan plan;

    public SellAllConfirmMenu(CentricXMCPlugin plugin, SellService.Plan plan) {
        super(Text.mm(plugin.style().root().getString("sell-all-confirm.title", "<dark_gray>Confirm: sell everything?")), 27);
        this.plugin = plugin;
        this.plan = plan;
    }

    @Override
    protected void build() {
        var style = plugin.style();
        var eco = plugin.economy();
        ConfigurationSection cfg = style.root().getConfigurationSection("sell-all-confirm");

        List<String> lore = new ArrayList<>();
        Map<String, String> header = Map.of("items", String.valueOf(plan.itemCount()), "types", String.valueOf(plan.lines().size()),
                "total", eco.format(plan.totalCents()));
        for (String line : cfg.getStringList("summary.lore-header")) {
            lore.add(Text.fill(line, header));
        }
        int shown = 0;
        for (SellLine l : plan.lines()) {
            if (shown++ >= MAX_LINES) {
                break;
            }
            Material m = Material.matchMaterial(l.material());
            lore.add(Text.fill(cfg.getString("summary.line", "{item} x{amount}"), Map.of(
                    "item", m == null ? l.material() : Items.prettyName(m), "amount", String.valueOf(l.amount()),
                    "total", eco.format(l.totalCents()), "multiplier", Multipliers.format(l.multiplierMilli()))));
        }
        if (plan.lines().size() > MAX_LINES) {
            lore.add(Text.fill(cfg.getString("summary.more-line", "...and {more} more"),
                    Map.of("more", String.valueOf(plan.lines().size() - MAX_LINES))));
        }
        ItemStack summary = Items.icon(Material.CHEST, cfg.getString("summary.name", "<yellow>Summary"), lore, 1);
        set(13, summary, null);
        set(11, style.fromSection(cfg.getConfigurationSection("confirm"), header, "name", "lore"), (p, click) -> {
            plugin.sounds().play(p, "menu-click");
            p.closeInventory();
            plugin.sellService().sellAll(p, null);
        });
        set(15, style.fromSection(cfg.getConfigurationSection("cancel"), Map.of(), "name", "lore"), (p, click) -> {
            plugin.sounds().play(p, "menu-click");
            p.closeInventory();
        });
        fillEmpty(style.filler());
    }
}
