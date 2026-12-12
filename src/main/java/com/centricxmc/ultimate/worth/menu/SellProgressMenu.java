package com.centricxmc.ultimate.worth.menu;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import com.centricxmc.ultimate.worth.Multipliers;
import com.centricxmc.ultimate.worth.WorthTable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /sellmulti and /sellprogress: one icon per worth category with the player's multiplier and progress. */
public final class SellProgressMenu extends Menu {
    public enum Mode { MULTIPLIER, PROGRESS }

    private static final int MAX_CATEGORIES = 45;

    private final CentricXMCPlugin plugin;
    private final Player viewer;
    private final Mode mode;

    public SellProgressMenu(CentricXMCPlugin plugin, Player viewer, Mode mode) {
        super(Text.mm(plugin.style().root().getString(mode == Mode.MULTIPLIER ? "sell-progress.title-multiplier" : "sell-progress.title-progress",
                "<dark_gray>Sell progress")), sizeFor(plugin));
        this.plugin = plugin;
        this.viewer = viewer;
        this.mode = mode;
    }

    private static int sizeFor(CentricXMCPlugin plugin) {
        int n = Math.min(MAX_CATEGORIES, plugin.worth().table().categories().size());
        int rows = (n + 8) / 9 + 1;
        return Math.max(18, Math.min(54, rows * 9));
    }

    @Override
    protected void build() {
        var style = plugin.style();
        var eco = plugin.economy();
        Multipliers multi = plugin.worth().multipliers();
        ConfigurationSection cfg = style.root().getConfigurationSection("sell-progress");
        List<WorthTable.Category> cats = plugin.worth().table().categories();
        Map<String, Long> earnedMap = plugin.progress().snapshot(viewer.getUniqueId());
        String rank = multi.rankId(viewer::hasPermission);
        for (int i = 0; i < cats.size() && i < MAX_CATEGORIES; i++) {
            WorthTable.Category cat = cats.get(i);
            long earned = earnedMap.getOrDefault(cat.id(), 0L);
            int total = multi.effectiveMilli(viewer::hasPermission, cat.id(), earned);
            int bonus = multi.bonusMilli(cat.id(), earned);
            Optional<Multipliers.Tier> next = multi.nextTier(cat.id(), earned);
            long previous = 0;
            for (Multipliers.Tier t : multi.tiers(cat.id())) {
                if (earned >= t.earnedCents()) {
                    previous = t.earnedCents();
                }
            }
            Map<String, String> ph = new HashMap<>();
            ph.put("category", Text.strip(cat.displayName()));
            ph.put("earned", eco.format(earned));
            ph.put("multiplier", Multipliers.format(total));
            ph.put("rank", rank == null ? cfg.getString("no-rank", "none") : rank);
            ph.put("rank_multiplier", Multipliers.format(multi.rankMilli(viewer::hasPermission)));
            ph.put("bonus", Multipliers.format(bonus));
            if (next.isPresent()) {
                long target = next.get().earnedCents();
                long span = Math.max(1, target - previous);
                int percent = (int) Math.max(0, Math.min(100, (earned - previous) * 100 / span));
                ph.put("next_target", eco.format(target));
                ph.put("remaining", eco.format(Math.max(0, target - earned)));
                ph.put("next_bonus", Multipliers.format(next.get().bonusMilli()));
                ph.put("percent", String.valueOf(percent));
                ph.put("bar", bar(percent));
            }
            String key;
            if (mode == Mode.MULTIPLIER) {
                key = "lore-multiplier";
            } else if (!multi.progressEnabled()) {
                key = "lore-progress-disabled";
            } else if (next.isEmpty()) {
                key = "lore-progress-maxed";
            } else {
                key = "lore-progress";
            }
            List<String> lore = new ArrayList<>();
            for (String line : cfg.getStringList(key)) {
                lore.add(Text.fill(line, ph));
            }
            Material icon = Material.matchMaterial(cat.icon());
            ItemStack stack = Items.icon(icon == null ? Material.PAPER : icon, Text.fill(cfg.getString("name", "{category}"), ph), lore, 1);
            set(i, stack, null);
        }
        set(size() - 5, style.button("close", Map.of("page", "1", "pages", "1")), (p, click) -> p.closeInventory());
        fillEmpty(style.filler());
    }

    private static String bar(int percent) {
        int filled = Math.max(0, Math.min(10, percent / 10));
        return "<green>" + "|".repeat(filled) + "<dark_gray>" + "|".repeat(10 - filled);
    }
}
