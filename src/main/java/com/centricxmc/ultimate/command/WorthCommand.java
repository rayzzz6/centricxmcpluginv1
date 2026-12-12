package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.config.ConfigException;
import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.worth.Multipliers;
import com.centricxmc.ultimate.worth.WorthTable;
import com.centricxmc.ultimate.worth.menu.WorthBrowserMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** /worth [hand | &lt;item&gt; | reload] */
public final class WorthCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public WorthCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reload(sender);
            return true;
        }
        if (!sender.hasPermission("centricxmc.worth.use")) {
            msg.send(sender, "general.no-permission");
            return true;
        }
        if (!(sender instanceof Player p)) {
            msg.send(sender, "general.players-only");
            return true;
        }
        if (args.length == 0) {
            if (plugin.worth().table().size() == 0) {
                msg.send(p, "sell.no-prices");
                return true;
            }
            plugin.sounds().play(p, "menu-open");
            WorthBrowserMenu.open(plugin, p, null, WorthBrowserMenu.Sort.CATEGORY, 1);
            return true;
        }
        if (args.length > 1) {
            msg.send(p, "general.usage", "usage", "/worth [hand|<item>]");
            return true;
        }
        Material m;
        int stack;
        if (args[0].equalsIgnoreCase("hand")) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) {
                msg.send(p, "sell.hand-nothing");
                return true;
            }
            m = hand.getType();
            stack = hand.getAmount();
        } else {
            m = Items.material(args[0]);
            if (m == null) {
                msg.send(p, "worth.unknown-item", "item", args[0]);
                return true;
            }
            stack = 1;
        }
        WorthTable.Entry e = plugin.worth().table().get(m.name());
        if (e == null) {
            msg.send(p, "worth.not-sellable", "item", Items.prettyName(m));
            return true;
        }
        var eco = plugin.economy();
        int milli = plugin.sellService().multiplierFor(p, e.category());
        msg.send(p, "worth.line", "item", Items.prettyName(m), "price", eco.format(Multipliers.payout(e.cents(), 1, milli)),
                "base", eco.format(e.cents()), "multiplier", Multipliers.format(milli));
        if (stack > 1) {
            msg.send(p, "worth.stack", "amount", String.valueOf(stack), "total", eco.format(Multipliers.payout(e.cents(), stack, milli)));
        }
        return true;
    }

    private void reload(CommandSender sender) {
        var msg = plugin.messages();
        if (!sender.hasPermission("centricxmc.admin.reload")) {
            msg.send(sender, "general.no-permission");
            return;
        }
        try {
            var report = plugin.reloadAll();
            report.warnings().forEach(w -> plugin.getLogger().warning(w));
            UUID id = sender instanceof Player p ? p.getUniqueId() : null;
            plugin.audit().log(id, sender.getName(), "RELOAD", null, "via /worth, warnings=" + report.warnings().size());
            msg.send(sender, "admin.reload-ok");
            if (!report.warnings().isEmpty()) {
                msg.send(sender, "admin.reload-warnings", "count", String.valueOf(report.warnings().size()));
            }
        } catch (ConfigException e) {
            plugin.getLogger().warning("Reload failed: " + e.getMessage());
            msg.send(sender, "admin.reload-failed", "error", String.valueOf(e.getMessage()));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> options = new ArrayList<>(List.of("hand"));
        if (sender.hasPermission("centricxmc.admin.reload")) {
            options.add("reload");
        }
        String typed = args[0].toLowerCase(Locale.ROOT);
        if (typed.length() >= 2) {
            for (WorthTable.Entry e : plugin.worth().table().all()) {
                if (e.material().toLowerCase(Locale.ROOT).startsWith(typed) && options.size() < 60) {
                    options.add(e.material().toLowerCase(Locale.ROOT));
                }
            }
        }
        return TabHelper.filter(options, args[0]);
    }
}
