package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.config.ConfigException;
import com.centricxmc.ultimate.config.ValidationReport;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** /centricxmc reload | status | debug */
public final class AdminCommand implements CommandExecutor, TabCompleter {
    private final CentricXMCPlugin plugin;

    public AdminCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (args.length != 1) {
            msg.send(sender, "admin.usage");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> reload(sender);
            case "status" -> status(sender);
            case "debug" -> debug(sender);
            default -> msg.send(sender, "admin.usage");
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
            ValidationReport report = plugin.reloadAll();
            report.warnings().forEach(w -> plugin.getLogger().warning(w));
            UUID id = sender instanceof Player p ? p.getUniqueId() : null;
            plugin.audit().log(id, sender.getName(), "RELOAD", null, "warnings=" + report.warnings().size());
            msg.send(sender, "admin.reload-ok");
            if (!report.warnings().isEmpty()) {
                msg.send(sender, "admin.reload-warnings", "count", String.valueOf(report.warnings().size()));
            }
        } catch (ConfigException e) {
            plugin.getLogger().warning("Reload failed: " + e.getMessage());
            msg.send(sender, "admin.reload-failed", "error", String.valueOf(e.getMessage()));
        }
    }

    private void status(CommandSender sender) {
        var msg = plugin.messages();
        if (!sender.hasPermission("centricxmc.admin.status")) {
            msg.send(sender, "general.no-permission");
            return;
        }
        var db = plugin.database();
        msg.send(sender, "admin.status-header", "version", plugin.getPluginMeta().getVersion());
        db.ping().whenComplete((ms, err) -> plugin.sync(() -> {
            String state = err == null ? "<green>online" : "<red>ERROR";
            msg.send(sender, "admin.status-db", "type", db.settings().describe(), "state", err == null ? "online" : "ERROR",
                    "ping", err == null ? String.valueOf(ms) : "-", "schema", String.valueOf(db.schemaVersion()));
            msg.send(sender, "admin.status-cache", "accounts", String.valueOf(plugin.economy().cachedAccounts()),
                    "categories", String.valueOf(plugin.shopManager().categoryCount()),
                    "items", String.valueOf(plugin.shopManager().itemCount()));
        }));
    }

    private void debug(CommandSender sender) {
        var msg = plugin.messages();
        if (!sender.hasPermission("centricxmc.admin.debug")) {
            msg.send(sender, "general.no-permission");
            return;
        }
        String[] lines = {
                "CentricXMC " + plugin.getPluginMeta().getVersion(),
                "Server: " + Bukkit.getName() + " " + Bukkit.getMinecraftVersion() + " / " + Bukkit.getVersion(),
                "Java: " + System.getProperty("java.version"),
                "Database: " + plugin.database().settings().describe() + ", available=" + plugin.database().isAvailable()
                        + ", schema=v" + plugin.database().schemaVersion(),
                "Last DB error: " + (plugin.database().lastError().isEmpty() ? "none" : plugin.database().lastError()),
                "Cached accounts: " + plugin.economy().cachedAccounts() + ", online players: " + Bukkit.getOnlinePlayers().size(),
                "Optional plugins: Vault=" + Bukkit.getPluginManager().isPluginEnabled("Vault")
                        + " (not integrated yet), PlaceholderAPI=" + Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")
                        + " (not integrated yet)"
        };
        for (String l : lines) {
            sender.sendMessage(net.kyori.adventure.text.Component.text(l));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        return args.length == 1 ? TabHelper.filter(List.of("reload", "status", "debug"), args[0]) : List.of();
    }
}
