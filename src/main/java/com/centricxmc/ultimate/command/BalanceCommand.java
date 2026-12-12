package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /balance [player] */
public final class BalanceCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public BalanceCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (!sender.hasPermission("centricxmc.economy.balance")) {
            msg.send(sender, "general.no-permission");
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                msg.send(sender, "general.players-only");
                return true;
            }
            eco.balanceOf(p.getUniqueId()).whenComplete((bal, err) -> plugin.sync(() -> {
                if (err != null) {
                    msg.send(p, "general.database-error");
                } else if (bal.isEmpty()) {
                    msg.send(p, "general.economy-unavailable");
                } else {
                    msg.send(p, "economy.balance-self", "balance", eco.format(bal.get()));
                }
            }));
            return true;
        }
        if (!sender.hasPermission("centricxmc.economy.balance.others")) {
            msg.send(sender, "general.no-permission");
            return true;
        }
        String name = args[0];
        Lookup.account(plugin, name).whenComplete((acc, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
            } else if (acc.isEmpty()) {
                msg.send(sender, "general.player-not-found", "player", name);
            } else {
                msg.send(sender, "economy.balance-other", "player", acc.get().name(), "balance", eco.format(acc.get().balance()));
            }
        }));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return args.length == 1 ? TabHelper.players(args[0]) : List.of();
    }
}
