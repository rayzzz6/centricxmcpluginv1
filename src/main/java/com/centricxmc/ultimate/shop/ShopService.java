package com.centricxmc.ultimate.shop;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.economy.EconomyService;
import com.centricxmc.ultimate.economy.TxResult;
import com.centricxmc.ultimate.economy.TxType;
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
 * Buy/sell transactions. Money moves through {@link EconomyService} (async, atomic, ledgered);
 * inventory changes happen on the main thread. A player can only have ONE shop action in flight.
 *
 * <p>Buy: check space -> withdraw (async) -> give items (main). If the items cannot be delivered
 * (player left, inventory full) the money is refunded.
 * <br>Sell: remove items (main) -> deposit (async). If the deposit fails the items are returned.
 */
public final class ShopService {
    private final CentricXMCPlugin plugin;
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    public ShopService(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    /** Stop accepting new actions (plugin disabling). */
    public void shutdown() {
        closed = true;
    }

    public boolean isBusy(Player p) {
        return busy.contains(p.getUniqueId());
    }

    // ------------------------------------------------------------------ inventory helpers

    /** How many more of this material (as plain items) fit into the main inventory slots. */
    public static int freeSpace(Player p, Material m) {
        ItemStack plain = new ItemStack(m);
        int max = m.getMaxStackSize();
        int space = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s == null || s.getType() == Material.AIR) {
                space += max;
            } else if (s.isSimilar(plain)) {
                space += Math.max(0, max - s.getAmount());
            }
        }
        return space;
    }

    /** Count of plain (unmodified) items of this material in the main inventory slots. */
    public static int countPlain(Player p, Material m) {
        ItemStack plain = new ItemStack(m);
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s != null && s.isSimilar(plain)) {
                n += s.getAmount();
            }
        }
        return n;
    }

    private static boolean removePlain(Player p, Material m, int amount) {
        if (countPlain(p, m) < amount) {
            return false;
        }
        PlayerInventory inv = p.getInventory();
        ItemStack plain = new ItemStack(m);
        ItemStack[] contents = inv.getStorageContents();
        int left = amount;
        for (int i = 0; i < contents.length && left > 0; i++) {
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
        inv.setStorageContents(contents);
        return true;
    }

    private static void give(Player p, Material m, int amount) {
        var leftover = p.getInventory().addItem(new ItemStack(m, amount));
        leftover.values().forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest));
    }

    // ------------------------------------------------------------------ access

    public boolean mayUse(Player p, ShopCategory c) {
        return p.hasPermission("centricxmc.shop.use") && (c.permission().isBlank() || p.hasPermission(c.permission()));
    }

    public boolean mayUse(Player p, ShopItem i) {
        return p.hasPermission("centricxmc.shop.use") && (i.permission().isBlank() || p.hasPermission(i.permission()));
    }

    // ------------------------------------------------------------------ buy

    /** Main thread only. {@code done} runs on the main thread after the attempt finished. */
    public void buy(Player p, ShopItem item, int amount, Runnable done) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (closed) {
            return;
        }
        if (!mayUse(p, item)) {
            msg.send(p, "shop.item-no-permission");
            plugin.sounds().play(p, "menu-error");
            return;
        }
        if (!item.buyable()) {
            msg.send(p, "shop.item-not-for-sale");
            return;
        }
        if (amount < 1 || amount > item.maxPurchase()) {
            amount = Math.max(1, Math.min(amount, item.maxPurchase()));
        }
        final int qty = amount;
        final long total;
        try {
            total = Math.multiplyExact(item.buyPrice(), (long) qty);
        } catch (ArithmeticException e) {
            msg.send(p, "general.invalid-amount");
            return;
        }
        if (freeSpace(p, item.material()) < qty) {
            msg.send(p, "shop.no-space", "amount", String.valueOf(qty), "item", item.plainName());
            plugin.sounds().play(p, "menu-error");
            return;
        }
        if (!busy.add(p.getUniqueId())) {
            msg.send(p, "shop.busy");
            return;
        }
        final UUID id = p.getUniqueId();
        final String ref = EconomyService.newRef();
        eco.withdraw(id, total, TxType.SHOP_BUY, "shop buy " + item.categoryId() + "/" + item.id() + " x" + qty, ref)
                .whenComplete((result, error) -> plugin.syncOrLog(() -> {
                    busy.remove(id);
                    Player online = Bukkit.getPlayer(id);
                    TxResult res = error != null ? TxResult.failure(TxResult.Status.DATABASE_ERROR) : result;
                    if (!res.success()) {
                        if (online != null) {
                            switch (res.status()) {
                                case INSUFFICIENT_FUNDS -> msg.send(online, "shop.not-enough-money",
                                        "price", eco.format(total), "balance", eco.format(eco.cachedBalance(id).orElse(0L)));
                                case ACCOUNT_NOT_FOUND -> msg.send(online, "general.economy-unavailable");
                                default -> msg.send(online, "general.database-error");
                            }
                            plugin.sounds().play(online, "menu-error");
                        }
                        finish(done);
                        return;
                    }
                    if (online == null || !online.isOnline() || freeSpace(online, item.material()) < qty) {
                        eco.deposit(id, total, TxType.REFUND, "refund shop buy " + item.id() + " x" + qty, "refund:" + ref)
                                .whenComplete((r, e) -> {
                                    if (e != null || !r.success()) {
                                        plugin.getLogger().severe("REFUND FAILED player=" + id + " amount=" + total + " ref=" + ref);
                                    }
                                });
                        if (online != null) {
                            msg.send(online, "shop.refunded", "price", eco.format(total));
                        }
                        finish(done);
                        return;
                    }
                    give(online, item.material(), qty);
                    msg.send(online, "shop.bought", "amount", String.valueOf(qty), "item", item.plainName(),
                            "price", eco.format(total));
                    plugin.sounds().play(online, "buy-success");
                    finish(done);
                }, "player=" + id + " buy " + item.id() + " x" + qty + " total=" + total + " ref=" + ref));
    }

    // ------------------------------------------------------------------ sell

    public void sell(Player p, ShopItem item, int amount, Runnable done) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (closed) {
            return;
        }
        if (!mayUse(p, item)) {
            msg.send(p, "shop.item-no-permission");
            plugin.sounds().play(p, "menu-error");
            return;
        }
        if (!item.sellable()) {
            msg.send(p, "shop.item-not-sellable");
            return;
        }
        final int qty = Math.max(1, amount);
        final long payout;
        try {
            payout = Math.multiplyExact(item.sellPrice(), (long) qty);
        } catch (ArithmeticException e) {
            msg.send(p, "general.invalid-amount");
            return;
        }
        if (countPlain(p, item.material()) < qty) {
            msg.send(p, "shop.not-enough-items", "amount", String.valueOf(qty), "item", item.plainName());
            plugin.sounds().play(p, "menu-error");
            return;
        }
        if (!busy.add(p.getUniqueId())) {
            msg.send(p, "shop.busy");
            return;
        }
        if (!removePlain(p, item.material(), qty)) {
            busy.remove(p.getUniqueId());
            msg.send(p, "shop.not-enough-items", "amount", String.valueOf(qty), "item", item.plainName());
            return;
        }
        final UUID id = p.getUniqueId();
        final String ref = EconomyService.newRef();
        eco.deposit(id, payout, TxType.SHOP_SELL, "shop sell " + item.categoryId() + "/" + item.id() + " x" + qty, ref)
                .whenComplete((result, error) -> plugin.syncOrLog(() -> {
                    busy.remove(id);
                    Player online = Bukkit.getPlayer(id);
                    TxResult res = error != null ? TxResult.failure(TxResult.Status.DATABASE_ERROR) : result;
                    if (res.success()) {
                        if (online != null) {
                            msg.send(online, "shop.sold", "amount", String.valueOf(qty), "item", item.plainName(),
                                    "price", eco.format(payout));
                            plugin.sounds().play(online, "sell-success");
                        }
                        finish(done);
                        return;
                    }
                    // Deposit failed: give the items back.
                    if (online != null) {
                        give(online, item.material(), qty);
                        msg.send(online, res.status() == TxResult.Status.BALANCE_LIMIT ? "shop.balance-limit" : "general.database-error");
                        plugin.sounds().play(online, "menu-error");
                    } else {
                        plugin.getLogger().log(Level.SEVERE, "SELL FAILED and player is offline; items lost: player=" + id
                                + " item=" + item.material() + " x" + qty + " ref=" + ref);
                    }
                    finish(done);
                }, "player=" + id + " sell " + item.id() + " x" + qty + " payout=" + payout + " ref=" + ref));
    }

    private static void finish(Runnable done) {
        if (done != null) {
            done.run();
        }
    }
}
