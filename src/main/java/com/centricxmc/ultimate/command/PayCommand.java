package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.economy.Money;
import com.centricxmc.ultimate.economy.TxResult;
import com.centricxmc.ultimate.economy.TxType;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /pay <player> <amount> */
public final class PayCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;
    private final Map<UUID, Long> lastPay = new ConcurrentHashMap<>();
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();

    public PayCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    /** Called on quit so the maps never grow. */
    public void forget(UUID id) {
        lastPay.remove(id);
        inFlight.remove(id);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (!(sender instanceof Player p)) {
            msg.send(sender, "general.players-only");
            return true;
        }
        if (!p.hasPermission("centricxmc.economy.pay")) {
            msg.send(p, "general.no-permission");
            return true;
        }
        if (args.length != 2) {
            msg.send(p, "economy.pay-usage");
            return true;
        }
        OptionalLong parsed = Money.parse(args[1]);
        if (parsed.isEmpty() || parsed.getAsLong() <= 0) {
            msg.send(p, "general.invalid-amount");
            return true;
        }
        final long amount = parsed.getAsLong();
        var settings = eco.settings();
        if (amount < settings.minPayment()) {
            msg.send(p, "economy.pay-too-small", "minimum", eco.format(settings.minPayment()));
            return true;
        }
        if (args[0].equalsIgnoreCase(p.getName())) {
            msg.send(p, "economy.pay-self");
            return true;
        }
        long now = System.currentTimeMillis();
        Long last = lastPay.get(p.getUniqueId());
        if (last != null && settings.payCooldownMillis() > 0 && now - last < settings.payCooldownMillis()) {
            long left = (settings.payCooldownMillis() - (now - last) + 999) / 1000;
            msg.send(p, "economy.pay-cooldown", "seconds", String.valueOf(left));
            return true;
        }
        if (!inFlight.add(p.getUniqueId())) {
            return true; // previous /pay still processing; ignore spam
        }
        final UUID fromId = p.getUniqueId();
        final String targetName = args[0];
        Lookup.account(plugin, targetName).thenCompose(target -> {
            if (target.isEmpty()) {
                return java.util.concurrent.CompletableFuture.completedFuture(new Outcome(null, null));
            }
            if (target.get().uuid().equals(fromId)) {
                return java.util.concurrent.CompletableFuture.completedFuture(new Outcome(target.get().name(), TxResult.failure(TxResult.Status.INVALID_AMOUNT)));
            }
            return eco.transfer(fromId, target.get().uuid(), amount, TxType.PAY, "pay " + p.getName() + " -> " + target.get().name())
                    .thenApply(r -> new Outcome(target.get().name(), r)).thenApply(o -> o.withTarget(target.get().uuid()));
        }).whenComplete((outcome, err) -> plugin.sync(() -> {
            inFlight.remove(fromId);
            Player self = Bukkit.getPlayer(fromId);
            if (self == null) {
                return;
            }
            if (err != null || outcome.result == null && outcome.name != null) {
                msg.send(self, "general.database-error");
                return;
            }
            if (outcome.name == null) {
                msg.send(self, "general.player-not-found", "player", targetName);
                return;
            }
            switch (outcome.result.status()) {
                case SUCCESS -> {
                    lastPay.put(fromId, System.currentTimeMillis());
                    msg.send(self, "economy.pay-sent", "player", outcome.name, "amount", eco.format(amount));
                    plugin.sounds().play(self, "pay-sent");
                    Player recipient = outcome.target == null ? null : Bukkit.getPlayer(outcome.target);
                    if (recipient != null) {
                        msg.send(recipient, "economy.pay-received", "player", self.getName(), "amount", eco.format(amount));
                        plugin.sounds().play(recipient, "pay-received");
                    }
                }
                case INSUFFICIENT_FUNDS -> msg.send(self, "economy.pay-insufficient",
                        "balance", eco.format(eco.cachedBalance(fromId).orElse(0L)));
                case BALANCE_LIMIT -> msg.send(self, "economy.pay-limit", "player", outcome.name);
                case ACCOUNT_NOT_FOUND -> msg.send(self, "general.economy-unavailable");
                case INVALID_AMOUNT -> msg.send(self, "economy.pay-self");
                default -> msg.send(self, "general.database-error");
            }
        }));
        return true;
    }

    private static final class Outcome {
        final String name;
        final TxResult result;
        final UUID target;

        Outcome(String name, TxResult result) {
            this(name, result, null);
        }

        Outcome(String name, TxResult result, UUID target) {
            this.name = name;
            this.result = result;
            this.target = target;
        }

        Outcome withTarget(UUID id) {
            return new Outcome(name, result, id);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            return TabHelper.players(args[0]);
        }
        return args.length == 2 ? List.of("100", "1k", "10k") : List.of();
    }
}
