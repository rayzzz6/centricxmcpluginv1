package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.economy.AccountInfo;
import com.centricxmc.ultimate.economy.Money;
import com.centricxmc.ultimate.economy.TxResult;
import com.centricxmc.ultimate.economy.TxType;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /money - own balance, plus admin give/take/set/stats and transaction history. */
public final class MoneyCommand implements CommandExecutor, TabCompleter {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private final CentricXMCPlugin plugin;
    private final BalanceCommand balance;

    public MoneyCommand(CentricXMCPlugin plugin, BalanceCommand balance) {
        this.plugin = plugin;
        this.balance = balance;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (args.length == 0) {
            return balance.onCommand(sender, cmd, label, args);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "give", "take", "set" -> admin(sender, sub, args);
            case "stats" -> stats(sender);
            case "history" -> history(sender, args);
            default -> msg.send(sender, "economy.money-usage");
        }
        return true;
    }

    private boolean denyUnlessAdmin(CommandSender sender) {
        if (!sender.hasPermission("centricxmc.economy.admin")) {
            plugin.messages().send(sender, "general.no-permission");
            return true;
        }
        return false;
    }

    private void audit(CommandSender sender, String action, String target, String details) {
        UUID id = sender instanceof Player p ? p.getUniqueId() : null;
        plugin.audit().log(id, sender.getName(), action, target, details);
    }

    private void admin(CommandSender sender, String sub, String[] args) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (denyUnlessAdmin(sender)) {
            return;
        }
        if (args.length != 3) {
            msg.send(sender, "economy.money-usage");
            return;
        }
        OptionalLong parsed = Money.parse(args[2]);
        if (parsed.isEmpty() || (parsed.getAsLong() <= 0 && !sub.equals("set"))) {
            msg.send(sender, "general.invalid-amount");
            return;
        }
        final long amount = parsed.getAsLong();
        Lookup.account(plugin, args[1]).thenCompose(acc -> {
            if (acc.isEmpty()) {
                return CompletableFuture.completedFuture(new Object[] {null, null});
            }
            AccountInfo a = acc.get();
            String note = "by " + sender.getName();
            CompletableFuture<TxResult> op = switch (sub) {
                case "give" -> eco.deposit(a.uuid(), amount, TxType.ADMIN_GIVE, note);
                case "take" -> eco.withdraw(a.uuid(), amount, TxType.ADMIN_TAKE, note);
                default -> eco.setBalance(a.uuid(), amount, note);
            };
            return op.thenApply(r -> new Object[] {a, r});
        }).whenComplete((res, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
                return;
            }
            if (res[0] == null) {
                msg.send(sender, "general.player-not-found", "player", args[1]);
                return;
            }
            AccountInfo a = (AccountInfo) res[0];
            TxResult r = (TxResult) res[1];
            if (!r.success()) {
                switch (r.status()) {
                    case INSUFFICIENT_FUNDS -> msg.send(sender, "economy.admin-take-insufficient",
                            "player", a.name(), "balance", eco.format(a.balance()));
                    case BALANCE_LIMIT -> msg.send(sender, "economy.admin-limit");
                    default -> msg.send(sender, "general.database-error");
                }
                return;
            }
            long after = sub.equals("take") ? r.fromBalanceAfter() : r.toBalanceAfter();
            audit(sender, "MONEY_" + sub.toUpperCase(Locale.ROOT), a.name(), "amount=" + amount + " balanceAfter=" + after);
            msg.send(sender, "economy.admin-" + sub, "player", a.name(), "amount", eco.format(amount),
                    "balance", eco.format(after));
        }));
    }

    private void stats(CommandSender sender) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (denyUnlessAdmin(sender)) {
            return;
        }
        eco.stats().whenComplete((s, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
                return;
            }
            msg.send(sender, "economy.stats", "accounts", String.valueOf(s.accounts()),
                    "total", eco.format(s.totalMoneyCents().min(java.math.BigInteger.valueOf(Long.MAX_VALUE)).longValue()),
                    "transactions", String.valueOf(s.transactions()));
        }));
    }

    private void history(CommandSender sender, String[] args) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (!sender.hasPermission("centricxmc.economy.history")) {
            msg.send(sender, "general.no-permission");
            return;
        }
        String targetName = null;
        int page = 1;
        for (int i = 1; i < args.length; i++) {
            try {
                page = Math.max(1, Math.min(10_000, Integer.parseInt(args[i])));
            } catch (NumberFormatException e) {
                targetName = args[i];
            }
        }
        if (targetName == null) {
            if (!(sender instanceof Player p)) {
                msg.send(sender, "general.players-only");
                return;
            }
            targetName = p.getName();
        } else if (!targetName.equalsIgnoreCase(sender.getName()) && denyUnlessAdmin(sender)) {
            return;
        }
        final int pageNo = page;
        final String lookupName = targetName;
        final int size = eco.settings().historyPageSize();
        Lookup.account(plugin, lookupName).thenCompose(acc -> {
            if (acc.isEmpty()) {
                return CompletableFuture.completedFuture(new Object[] {null, null});
            }
            return eco.history(acc.get().uuid(), (pageNo - 1) * size, size).thenApply(h -> new Object[] {acc.get(), h});
        }).whenComplete((res, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
                return;
            }
            if (res[0] == null) {
                msg.send(sender, "general.player-not-found", "player", lookupName);
                return;
            }
            @SuppressWarnings("unchecked")
            List<com.centricxmc.ultimate.economy.TxRecord> rows = (List<com.centricxmc.ultimate.economy.TxRecord>) res[1];
            if (rows.isEmpty()) {
                msg.send(sender, "economy.history-empty");
                return;
            }
            AccountInfo a = (AccountInfo) res[0];
            sender.sendMessage(msg.get("economy.history-header", "player", a.name(), "page", String.valueOf(pageNo)));
            for (var t : rows) {
                String signed = (t.to() != null && t.to().equals(a.uuid()) ? "+" : "-") + eco.format(t.amount());
                sender.sendMessage(msg.get("economy.history-line", "id", String.valueOf(t.id()),
                        "date", DATE.format(Instant.ofEpochMilli(t.createdAt())), "type", t.type(),
                        "amount", signed, "note", t.note() == null ? "" : t.note()));
            }
        }));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            List<String> subs = new java.util.ArrayList<>(List.of("history"));
            if (sender.hasPermission("centricxmc.economy.admin")) {
                subs.addAll(List.of("give", "take", "set", "stats"));
            }
            return TabHelper.filter(subs, args[0]);
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("stats")) {
            return TabHelper.players(args[1]);
        }
        return List.of();
    }
}
