package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import java.io.IOException;
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Handles both /spawn and /setspawn (they are registered to the same class). */
public final class SpawnCommand implements CommandExecutor {
    private final CentricXMCPlugin plugin;

    public SpawnCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        if (!(sender instanceof Player p)) {
            msg.send(sender, "general.players-only");
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("setspawn")) {
            if (!p.hasPermission("centricxmc.spawn.set")) {
                msg.send(p, "general.no-permission");
                return true;
            }
            try {
                plugin.spawn().set(plugin.configs(), p.getLocation());
            } catch (IOException e) {
                plugin.getLogger().warning("Could not save spawn.yml: " + e.getMessage());
                msg.send(p, "general.database-error");
                return true;
            }
            plugin.audit().log(p.getUniqueId(), p.getName(), "SETSPAWN", p.getWorld().getName(),
                    String.format("%.1f %.1f %.1f", p.getLocation().getX(), p.getLocation().getY(), p.getLocation().getZ()));
            msg.send(p, "spawn.set");
            return true;
        }
        if (!p.hasPermission("centricxmc.spawn.use")) {
            msg.send(p, "general.no-permission");
            return true;
        }
        if (plugin.spawn().teleport(p)) {
            msg.send(p, "spawn.teleported");
        } else {
            msg.send(p, "spawn.no-world");
        }
        return true;
    }
}
