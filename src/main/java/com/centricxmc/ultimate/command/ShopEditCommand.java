package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.config.ValidationReport;
import com.centricxmc.ultimate.shop.ShopCategory;
import com.centricxmc.ultimate.shop.ShopItem;
import com.centricxmc.ultimate.shop.ShopManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /shopedit <category> <item> <field> <value> - admin editor, writes shop.yml. */
public final class ShopEditCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public ShopEditCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (!sender.hasPermission("centricxmc.shop.edit")) {
            msg.send(sender, "general.no-permission");
            return true;
        }
        if (args.length != 4) {
            msg.send(sender, "shop.edit-usage");
            return true;
        }
        String field = args[2].toLowerCase(java.util.Locale.ROOT);
        ValidationReport report = new ValidationReport();
        ShopManager.EditResult result = plugin.shopManager().edit(plugin.configs(), args[0], args[1], field, args[3], report);
        switch (result) {
            case OK -> {
                UUID id = sender instanceof Player p ? p.getUniqueId() : null;
                plugin.audit().log(id, sender.getName(), "SHOP_EDIT", args[0] + "/" + args[1], field + "=" + args[3]);
                msg.send(sender, "shop.edit-done", "category", args[0], "item", args[1], "field", field, "value", args[3]);
            }
            case UNKNOWN_TARGET -> msg.send(sender, "shop.edit-unknown");
            case INVALID_VALUE -> msg.send(sender, "shop.edit-invalid", "field", field);
            case SAVE_FAILED -> msg.send(sender, "general.database-error");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (!sender.hasPermission("centricxmc.shop.edit")) {
            return List.of();
        }
        var shop = plugin.shopManager();
        switch (args.length) {
            case 1:
                return TabHelper.filter(shop.categories().stream().map(ShopCategory::id).toList(), args[0]);
            case 2:
                Optional<ShopCategory> cat = shop.category(args[0]);
                return cat.map(c -> TabHelper.filter(c.items().stream().map(ShopItem::id).toList(), args[1])).orElse(List.of());
            case 3:
                return TabHelper.filter(ShopManager.EDIT_FIELDS, args[2]);
            case 4:
                return args[2].equalsIgnoreCase("sell-enabled") || args[2].equalsIgnoreCase("enabled")
                        ? TabHelper.filter(List.of("true", "false"), args[3]) : List.of();
            default:
                return List.of();
        }
    }
}
