package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.worth.WorthTable;
import com.centricxmc.ultimate.worth.menu.SellProgressMenu;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /sellmulti (alias /sellmultiplier) and /sellprogress. */
public final class SellProgressCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public SellProgressCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (!(sender instanceof Player p)) {
            msg.send(sender, "general.players-only");
            return true;
        }
        boolean progress = cmd.getName().equalsIgnoreCase("sellprogress");
        if (!p.hasPermission(progress ? "centricxmc.sell.progress" : "centricxmc.sell.multi")) {
            msg.send(p, "general.no-permission");
            return true;
        }
        if (plugin.worth().table().categories().isEmpty()) {
            msg.send(p, "sell.no-prices");
            return true;
        }
        if (!plugin.progress().isLoaded(p.getUniqueId())) {
            plugin.loadProgress(p.getUniqueId());
            msg.send(p, "sell.not-ready");
            return true;
        }
        new SellProgressMenu(plugin, p, progress ? SellProgressMenu.Mode.PROGRESS : SellProgressMenu.Mode.MULTIPLIER).open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return List.of();
    }
}
