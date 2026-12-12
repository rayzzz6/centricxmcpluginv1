package com.centricxmc.ultimate.worth;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.economy.EconomyService;
import com.centricxmc.ultimate.economy.TxResult;
import com.centricxmc.ultimate.economy.TxType;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.worth.SellRepository.SellLine;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Sells items for their worth.yml value. Money and history are written in ONE database transaction
 * (see {@link EconomyService#deposit(UUID, long, TxType, String, String, com.centricxmc.ultimate.database.SqlWork)}),
 * so there is never a payout without a history entry or the other way round, and a repeated reference is rejected.
 *
 * <p>Flow: build a plan (main thread) -> remove the items (main thread) -> deposit + record history (database
 * thread) -> confirm / give the items back (main thread). A player can only have ONE sale in flight.
 */
public final class SellService {
    public static final TxType SELL = new TxType("SELL");

    public enum Source { HAND, ALL, MENU }

    /** Items that were priced, with the resulting lines and total (hundredths). */
    public record Plan(List<SellLine> lines, long totalCents, int itemCount, Map<Material, Integer> items) {
        public boolean isEmpty() {
            return lines.isEmpty() || totalCents <= 0;
        }
    }

    private final CentricXMCPlugin plugin;
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    public SellService(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    public void shutdown() {
        closed = true;
    }

    public boolean isBusy(Player p) {
        return busy.contains(p.getUniqueId());
    }

    // ------------------------------------------------------------------ item rules

    /** True for items without any custom data (name, enchantments, damage ...). */
    public static boolean isPlain(ItemStack s) {
        return s != null && s.getType() != Material.AIR && new ItemStack(s.getType()).isSimilar(s);
    }

    public boolean isSellable(ItemStack s) {
        return isPlain(s) && plugin.worth().table().get(s.getType().name()) != null;
    }

    /** Effective multiplier (thousandths) this player gets for a category right now. */
    public int multiplierFor(Player p, String category) {
        return plugin.worth().multipliers().effectiveMilli(p::hasPermission, category,
                plugin.progress().earned(p.getUniqueId(), category));
    }

    // ------------------------------------------------------------------ planning

    /** Prices a material->amount map for this player. Returns {@code null} on arithmetic overflow. */
    public Plan plan(Player p, Map<Material, Integer> items) {
        WorthTable table = plugin.worth().table();
        List<SellLine> lines = new ArrayList<>();
        Map<Material, Integer> used = new LinkedHashMap<>();
        long total = 0;
        int count = 0;
        try {
            for (Map.Entry<Material, Integer> e : items.entrySet()) {
                WorthTable.Entry w = table.get(e.getKey().name());
                if (w == null || e.getValue() <= 0) {
                    continue;
                }
                int milli = multiplierFor(p, w.category());
                long line = Multipliers.payout(w.cents(), e.getValue(), milli);
                if (line <= 0) {
                    continue;
                }
                lines.add(new SellLine(w.material(), w.category(), e.getValue(), w.cents(), milli, line));
                used.put(e.getKey(), e.getValue());
                total = Math.addExact(total, line);
                count = Math.addExact(count, e.getValue());
            }
        } catch (ArithmeticException ex) {
            return null;
        }
        lines.sort(Comparator.comparingInt((SellLine l) -> table.categoryIndex(l.category())).thenComparing(SellLine::material));
        return new Plan(lines, total, count, used);
    }

    /** Everything sellable in the player's inventory according to the /sellall rules. */
    public Map<Material, Integer> scanInventory(Player p, boolean includeHotbar, Material only) {
        Set<String> excluded = plugin.worth().settings().sellAllExcluded();
        Map<Material, Integer> out = new LinkedHashMap<>();
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            if (!includeHotbar && i < 9) {
                continue;
            }
            ItemStack s = contents[i];
            if (!isSellable(s)) {
                continue;
            }
            if (only != null && s.getType() != only) {
                continue;
            }
            if (only == null && excluded.contains(s.getType().name())) {
                continue;
            }
            out.merge(s.getType(), s.getAmount(), Integer::sum);
        }
        return out;
    }

    // ------------------------------------------------------------------ inventory helpers

    private static int count(PlayerInventory inv, Material m, boolean includeHotbar) {
        ItemStack plain = new ItemStack(m);
        int n = 0;
        ItemStack[] contents = inv.getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            if (!includeHotbar && i < 9) {
                continue;
            }
            if (contents[i] != null && contents[i].isSimilar(plain)) {
                n += contents[i].getAmount();
            }
        }
        return n;
    }

    /** Removes exactly the given amounts (plain items only). Verifies first, so it never removes half of a request. */
    private static boolean remove(Player p, Map<Material, Integer> items, boolean includeHotbar) {
        PlayerInventory inv = p.getInventory();
        for (Map.Entry<Material, Integer> e : items.entrySet()) {
            if (count(inv, e.getKey(), includeHotbar) < e.getValue()) {
                return false;
            }
        }
        ItemStack[] contents = inv.getStorageContents();
        for (Map.Entry<Material, Integer> e : items.entrySet()) {
            ItemStack plain = new ItemStack(e.getKey());
            int left = e.getValue();
            for (int i = 0; i < contents.length && left > 0; i++) {
                if (!includeHotbar && i < 9) {
                    continue;
                }
                ItemStack s = contents[i];
                if (s != null && s.isSimilar(plain)) {
                    int take = Math.min(left, s.getAmount());
                    left -= take;
                    if (take == s.getAmount()) {
                        contents[i] = null;
                    } else {
                        s.setAmount(s.getAmount() - take);
                    }
                }
            }
        }
        inv.setStorageContents(contents);
        return true;
    }

    /** Gives items back (inventory first, the rest is dropped at the player's feet). */
    public static void give(Player p, Map<Material, Integer> items) {
        for (Map.Entry<Material, Integer> e : items.entrySet()) {
            int left = e.getValue();
            int max = e.getKey().getMaxStackSize();
            while (left > 0) {
                int n = Math.min(left, max);
                p.getInventory().addItem(new ItemStack(e.getKey(), n))
                        .values().forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest));
                left -= n;
            }
        }
    }

    // ------------------------------------------------------------------ entry points (main thread)

    /** /sellhand: {@code amount} &lt;= 0 means the whole stack in hand. */
    public void sellHand(Player p, int amount, boolean allMatching, Runnable done) {
        var msg = plugin.messages();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!isPlain(hand)) {
            msg.send(p, "sell.hand-nothing");
            plugin.sounds().play(p, "menu-error");
            return;
        }
        Material m = hand.getType();
        if (plugin.worth().table().get(m.name()) == null) {
            msg.send(p, "sell.not-sellable", "item", Items.prettyName(m));
            plugin.sounds().play(p, "menu-error");
            return;
        }
        int have = count(p.getInventory(), m, true);
        int want = allMatching ? have : (amount <= 0 ? hand.getAmount() : amount);
        if (want > have) {
            msg.send(p, "sell.not-enough", "amount", String.valueOf(want), "item", Items.prettyName(m));
            plugin.sounds().play(p, "menu-error");
            return;
        }
        Map<Material, Integer> items = new LinkedHashMap<>();
        items.put(m, want);
        run(p, items, Source.HAND, true, done);
    }

    /** /sellall: sells everything sellable according to sell.yml. */
    public void sellAll(Player p, Runnable done) {
        var settings = plugin.worth().settings();
        Map<Material, Integer> items = scanInventory(p, settings.sellAllIncludeHotbar(), null);
        run(p, items, Source.ALL, settings.sellAllIncludeHotbar(), done);
    }

    /** For the sell menu: the items are already out of the menu; on failure they are handed back. */
    public void sellRemoved(Player p, Map<Material, Integer> items, Runnable done) {
        run(p, items, Source.MENU, false, done);
    }

    private void run(Player p, Map<Material, Integer> items, Source source, boolean includeHotbar, Runnable done) {
        var msg = plugin.messages();
        boolean fromMenu = source == Source.MENU;
        if (closed) {
            if (fromMenu) {
                give(p, items);
            }
            return;
        }
        if (!plugin.progress().isLoaded(p.getUniqueId())) {
            plugin.loadProgress(p.getUniqueId());
            msg.send(p, "sell.not-ready");
            if (fromMenu) {
                give(p, items);
            }
            return;
        }
        Plan plan = plan(p, items);
        if (plan == null) {
            msg.send(p, "general.invalid-amount");
            if (fromMenu) {
                give(p, items);
            }
            return;
        }
        if (plan.isEmpty()) {
            msg.send(p, "sell.nothing");
            plugin.sounds().play(p, "menu-error");
            if (fromMenu) {
                give(p, items);
            }
            return;
        }
        final UUID id = p.getUniqueId();
        if (!busy.add(id)) {
            msg.send(p, "sell.busy");
            if (fromMenu) {
                give(p, items);
            }
            return;
        }
        if (!fromMenu && !remove(p, plan.items(), includeHotbar)) {
            busy.remove(id);
            msg.send(p, "sell.nothing");
            return;
        }
        final String ref = "sell:" + UUID.randomUUID();
        final String name = p.getName();
        final long total = plan.totalCents();
        var eco = plugin.economy();
        var repo = plugin.sellRepository();
        eco.deposit(id, total, SELL, "sell " + source.name().toLowerCase(java.util.Locale.ROOT) + " " + plan.itemCount() + " items", ref,
                        c -> {
                            repo.record(c, id, name, ref, plan.lines(), source.name(), System.currentTimeMillis());
                            return null;
                        })
                .whenComplete((result, error) -> plugin.syncOrLog(() -> {
                    busy.remove(id);
                    Player online = Bukkit.getPlayer(id);
                    TxResult res = error != null ? TxResult.failure(TxResult.Status.DATABASE_ERROR) : result;
                    if (res.success()) {
                        for (SellLine l : plan.lines()) {
                            plugin.progress().add(id, l.category(), l.totalCents());
                        }
                        if (online != null) {
                            msg.send(online, "sell.sold", "items", String.valueOf(plan.itemCount()),
                                    "types", String.valueOf(plan.lines().size()), "total", eco.format(total),
                                    "multiplier", describeMultiplier(plan));
                            plugin.sounds().play(online, "sell-success");
                        }
                        finish(done);
                        return;
                    }
                    if (online != null) {
                        give(online, plan.items());
                        msg.send(online, res.status() == TxResult.Status.BALANCE_LIMIT ? "shop.balance-limit" : "general.database-error");
                        plugin.sounds().play(online, "menu-error");
                    } else {
                        plugin.getLogger().log(Level.SEVERE, "SELL FAILED and player is offline; items lost: player=" + id
                                + " items=" + plan.items() + " total=" + total + " ref=" + ref);
                    }
                    finish(done);
                }, "player=" + id + " sell total=" + total + " items=" + plan.items() + " ref=" + ref));
    }

    private static String describeMultiplier(Plan plan) {
        int min = Integer.MAX_VALUE;
        int max = 0;
        for (SellLine l : plan.lines()) {
            min = Math.min(min, l.multiplierMilli());
            max = Math.max(max, l.multiplierMilli());
        }
        return min == max ? Multipliers.format(min) + "x" : Multipliers.format(min) + "x-" + Multipliers.format(max) + "x";
    }

    private static void finish(Runnable done) {
        if (done != null) {
            done.run();
        }
    }
}
