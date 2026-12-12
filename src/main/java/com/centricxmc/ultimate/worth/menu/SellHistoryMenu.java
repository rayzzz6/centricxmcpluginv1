package com.centricxmc.ultimate.worth.menu;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import com.centricxmc.ultimate.worth.Multipliers;
import com.centricxmc.ultimate.worth.SellRepository.SellRecord;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /sellhistory: newest sales first. Pages are loaded from the database asynchronously. */
public final class SellHistoryMenu extends Menu {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final CentricXMCPlugin plugin;
    private final UUID targetId;
    private final String targetName;
    private final List<SellRecord> records;
    private final int page;
    private final int pages;

    private SellHistoryMenu(CentricXMCPlugin plugin, UUID targetId, String targetName, List<SellRecord> records, int page, int pages) {
        super(Text.mm(Text.fill(plugin.style().root().getString("sell-history.title", "<dark_gray>Sell history"),
                Map.of("player", targetName, "page", String.valueOf(page), "pages", String.valueOf(pages)))), 54);
        this.plugin = plugin;
        this.targetId = targetId;
        this.targetName = targetName;
        this.records = records;
        this.page = page;
        this.pages = pages;
    }

    /** Loads the page asynchronously, then opens the menu for {@code viewer} on the main thread. */
    public static void show(CentricXMCPlugin plugin, Player viewer, UUID targetId, String targetName, int requestedPage) {
        var repo = plugin.sellRepository();
        final int size = plugin.worth().settings().historyPageSize();
        repo.historyCount(targetId).thenCompose(count -> {
            int pages = (int) Math.max(1, (count + size - 1) / size);
            int page = Math.max(1, Math.min(requestedPage, pages));
            return repo.history(targetId, (page - 1) * size, size).thenApply(list -> new Object[] {list, page, pages, count});
        }).whenComplete((res, err) -> plugin.sync(() -> {
            if (!viewer.isOnline()) {
                return;
            }
            if (err != null) {
                plugin.messages().send(viewer, "general.database-error");
                return;
            }
            @SuppressWarnings("unchecked")
            List<SellRecord> list = (List<SellRecord>) res[0];
            if (list.isEmpty()) {
                plugin.messages().send(viewer, "sell.history-empty", "player", targetName);
                return;
            }
            new SellHistoryMenu(plugin, targetId, targetName, list, (Integer) res[1], (Integer) res[2]).open(viewer);
        }));
    }

    @Override
    protected void build() {
        var style = plugin.style();
        var eco = plugin.economy();
        ConfigurationSection cfg = style.root().getConfigurationSection("sell-history.entry");
        for (int i = 0; i < records.size() && i < 45; i++) {
            SellRecord r = records.get(i);
            Material m = Material.matchMaterial(r.material());
            if (m == null) {
                m = Material.PAPER;
            }
            Map<String, String> ph = Map.of(
                    "item", m == Material.PAPER && !"PAPER".equals(r.material()) ? r.material() : Items.prettyName(m),
                    "amount", String.valueOf(r.amount()),
                    "unit", eco.format(r.unitCents()),
                    "multiplier", Multipliers.format(r.multiplierMilli()),
                    "total", eco.format(r.totalCents()),
                    "date", DATE.format(java.time.Instant.ofEpochMilli(r.createdAt())),
                    "source", r.source().toLowerCase(java.util.Locale.ROOT),
                    "category", r.category());
            List<String> lore = new ArrayList<>();
            for (String line : cfg.getStringList("lore")) {
                lore.add(Text.fill(line, ph));
            }
            ItemStack icon = Items.icon(m, Text.fill(cfg.getString("name", "{item}"), ph), lore, 1);
            set(i, icon, null);
        }
        Map<String, String> pageInfo = Map.of("page", String.valueOf(page), "pages", String.valueOf(pages));
        if (page > 1) {
            set(45, style.button("previous-page", Map.of("page", String.valueOf(page - 1), "pages", String.valueOf(pages))),
                    (p, click) -> {
                        plugin.sounds().play(p, "menu-click");
                        show(plugin, p, targetId, targetName, page - 1);
                    });
        }
        if (page < pages) {
            set(53, style.button("next-page", Map.of("page", String.valueOf(page + 1), "pages", String.valueOf(pages))),
                    (p, click) -> {
                        plugin.sounds().play(p, "menu-click");
                        show(plugin, p, targetId, targetName, page + 1);
                    });
        }
        set(49, style.button("close", pageInfo), (p, click) -> p.closeInventory());
        fillEmpty(style.filler());
    }
}
