package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.shop.ShopCategory;
import com.centricxmc.ultimate.shop.ShopCategoryMenu;
import com.centricxmc.ultimate.shop.ShopMainMenu;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /shop [category] */
public final class ShopCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public ShopCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (!(sender instanceof Player p)) {
            msg.send(sender, "general.players-only");
            return true;
        }
        if (!p.hasPermission("centricxmc.shop.use")) {
            msg.send(p, "general.no-permission");
            return true;
        }
        if (plugin.shopManager().categoryCount() == 0) {
            msg.send(p, "shop.no-categories");
            return true;
        }
        if (args.length >= 1) {
            var cat = plugin.shopManager().category(args[0]).filter(ShopCategory::enabled);
            if (cat.isEmpty()) {
                msg.send(p, "shop.edit-unknown");
                return true;
            }
            if (!plugin.shopService().mayUse(p, cat.get())) {
                msg.send(p, "shop.category-no-permission");
                return true;
            }
            new ShopCategoryMenu(plugin, p, cat.get(), 1).open(p);
            return true;
        }
        new ShopMainMenu(plugin, p).open(p);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        return TabHelper.filter(plugin.shopManager().categories().stream().map(ShopCategory::id).toList(), args[0]);
    }
}
