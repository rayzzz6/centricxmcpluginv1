package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.worth.menu.SellHistoryMenu;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /sellhistory [player] [page] */
public final class SellHistoryCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public SellHistoryCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (!(sender instanceof Player p)) {
            msg.send(sender, "general.players-only");
            return true;
        }
        if (!p.hasPermission("centricxmc.sell.history")) {
            msg.send(p, "general.no-permission");
            return true;
        }
        String targetName = null;
        int page = 1;
        for (String arg : args) {
            try {
                page = Math.max(1, Math.min(10_000, Integer.parseInt(arg)));
            } catch (NumberFormatException e) {
                targetName = arg;
            }
        }
        if (targetName == null || targetName.equalsIgnoreCase(p.getName())) {
            SellHistoryMenu.show(plugin, p, p.getUniqueId(), p.getName(), page);
            return true;
        }
        if (!p.hasPermission("centricxmc.sell.history.others")) {
            msg.send(p, "general.no-permission");
            return true;
        }
        final int requested = page;
        Lookup.account(plugin, targetName).whenComplete((acc, err) -> plugin.sync(() -> {
            if (!p.isOnline()) {
                return;
            }
            if (err != null) {
                msg.send(p, "general.database-error");
                return;
            }
            if (acc.isEmpty()) {
                msg.send(p, "general.player-not-found", "player", args[0]);
                return;
            }
            SellHistoryMenu.show(plugin, p, acc.get().uuid(), acc.get().name(), requested);
        }));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return args.length == 1 && sender.hasPermission("centricxmc.sell.history.others") ? TabHelper.players(args[0]) : List.of();
    }
}
