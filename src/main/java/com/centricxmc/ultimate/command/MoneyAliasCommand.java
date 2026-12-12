package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/**
 * /addmoney, /removemoney, /setmoney: shortcuts for /money give|take|set. They run exactly the same code
 * (permission centricxmc.economy.admin, ledger entry, audit log) so there is only one admin money path.
 */
public final class MoneyAliasCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;
    private final MoneyCommand money;

    public MoneyAliasCommand(CentricXMCPlugin plugin, MoneyCommand money) {
        this.plugin = plugin;
        this.money = money;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        String sub = switch (name) {
            case "addmoney" -> "give";
            case "removemoney" -> "take";
            default -> "set";
        };
        if (!sender.hasPermission("centricxmc.economy.admin")) {
            plugin.messages().send(sender, "general.no-permission");
            return true;
        }
        if (args.length != 2) {
            plugin.messages().send(sender, "general.usage", "usage", "/" + name + " <player> <amount>");
            return true;
        }
        return money.onCommand(sender, cmd, label, new String[] {sub, args[0], args[1]});
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return args.length == 1 && sender.hasPermission("centricxmc.economy.admin") ? TabHelper.players(args[0]) : List.of();
    }
}
