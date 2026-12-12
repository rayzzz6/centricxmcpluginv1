package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.worth.SellService;
import com.centricxmc.ultimate.worth.menu.SellAllConfirmMenu;
import com.centricxmc.ultimate.worth.menu.SellMenu;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /sell (menu), /sellhand [amount|all], /sellall. */
public final class SellCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public SellCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (!(sender instanceof Player p)) {
            msg.send(sender, "general.players-only");
            return true;
        }
        String name = cmd.getName().toLowerCase(Locale.ROOT);
        String permission = switch (name) {
            case "sellhand" -> "centricxmc.sell.hand";
            case "sellall" -> "centricxmc.sell.all";
            default -> "centricxmc.sell.use";
        };
        if (!p.hasPermission(permission)) {
            msg.send(p, "general.no-permission");
            return true;
        }
        if (plugin.worth().table().size() == 0) {
            msg.send(p, "sell.no-prices");
            return true;
        }
        switch (name) {
            case "sellhand" -> sellHand(p, args);
            case "sellall" -> sellAll(p);
            default -> new SellMenu(plugin).open(p);
        }
        return true;
    }

    private void sellHand(Player p, String[] args) {
        var msg = plugin.messages();
        if (args.length > 1) {
            msg.send(p, "general.usage", "usage", "/sellhand [amount|all]");
            return;
        }
        int amount = 0;
        boolean all = false;
        if (args.length == 1) {
            if (args[0].equalsIgnoreCase("all")) {
                if (!plugin.worth().settings().sellHandAllArgument()) {
                    msg.send(p, "sell.hand-all-disabled");
                    return;
                }
                all = true;
            } else {
                try {
                    amount = Integer.parseInt(args[0]);
                } catch (NumberFormatException e) {
                    amount = -1;
                }
                if (amount < 1 || amount > 100_000) {
                    msg.send(p, "general.invalid-amount");
                    return;
                }
            }
        }
        plugin.sellService().sellHand(p, amount, all, null);
    }

    private void sellAll(Player p) {
        var msg = plugin.messages();
        SellService service = plugin.sellService();
        var settings = plugin.worth().settings();
        if (!settings.sellAllConfirm()) {
            service.sellAll(p, null);
            return;
        }
        if (!plugin.progress().isLoaded(p.getUniqueId())) {
            plugin.loadProgress(p.getUniqueId());
            msg.send(p, "sell.not-ready");
            return;
        }
        var items = service.scanInventory(p, settings.sellAllIncludeHotbar(), (Material) null);
        SellService.Plan plan = service.plan(p, items);
        if (plan == null) {
            msg.send(p, "general.invalid-amount");
            return;
        }
        if (plan.isEmpty()) {
            msg.send(p, "sell.nothing");
            plugin.sounds().play(p, "menu-error");
            return;
        }
        new SellAllConfirmMenu(plugin, plan).open(p);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (cmd.getName().equalsIgnoreCase("sellhand") && args.length == 1) {
            return TabHelper.filter(List.of("all"), args[0]);
        }
        return List.of();
    }
}
