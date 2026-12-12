package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.util.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** /topsell [sellers|items|stats] (alias /sellstats). Sellers is public; items and stats are admin only. */
public final class TopSellCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public TopSellCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        String sub = args.length == 0 ? "sellers" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "sellers" -> {
                if (!sender.hasPermission("centricxmc.sell.top")) {
                    msg.send(sender, "general.no-permission");
                    return true;
                }
                sellers(sender);
            }
            case "items", "stats" -> {
                if (!sender.hasPermission("centricxmc.sell.admin")) {
                    msg.send(sender, "general.no-permission");
                    return true;
                }
                if (sub.equals("items")) {
                    items(sender);
                } else {
                    stats(sender);
                }
            }
            default -> msg.send(sender, "general.usage", "usage", "/topsell [sellers|items|stats]");
        }
        return true;
    }

    private void sellers(CommandSender sender) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        int limit = plugin.worth().settings().topEntries();
        plugin.sellRepository().topSellers(limit).whenComplete((rows, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
                return;
            }
            if (rows.isEmpty()) {
                msg.send(sender, "topsell.empty");
                return;
            }
            msg.send(sender, "topsell.header-sellers");
            int rank = 1;
            for (var r : rows) {
                msg.send(sender, "topsell.line-seller", "rank", String.valueOf(rank++), "player", r.name(),
                        "items", String.valueOf(r.items()), "earned", eco.format(r.earnedCents()));
            }
        }));
    }

    private void items(CommandSender sender) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        int limit = plugin.worth().settings().topEntries();
        plugin.sellRepository().topMaterials(limit).whenComplete((rows, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
                return;
            }
            if (rows.isEmpty()) {
                msg.send(sender, "topsell.empty");
                return;
            }
            msg.send(sender, "topsell.header-items");
            int rank = 1;
            for (var r : rows) {
                Material m = Material.matchMaterial(r.material());
                msg.send(sender, "topsell.line-item", "rank", String.valueOf(rank++),
                        "item", m == null ? r.material() : Items.prettyName(m),
                        "items", String.valueOf(r.items()), "earned", eco.format(r.earnedCents()));
            }
        }));
    }

    private void stats(CommandSender sender) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        plugin.sellRepository().totals().whenComplete((t, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
                return;
            }
            msg.send(sender, "topsell.stats", "sales", String.valueOf(t.sales()), "items", String.valueOf(t.items()),
                    "earned", eco.format(t.earnedCents()));
        }));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> options = new ArrayList<>();
        if (sender.hasPermission("centricxmc.sell.top")) {
            options.add("sellers");
        }
        if (sender.hasPermission("centricxmc.sell.admin")) {
            options.addAll(List.of("items", "stats"));
        }
        return TabHelper.filter(options, args[0]);
    }
}
