package com.centricxmc.ultimate.listener;

import com.centricxmc.ultimate.CentricXMCPlugin;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Loads a player's account before they join (async thread) and releases it after they leave. */
public final class AccountListener implements Listener {
    private final CentricXMCPlugin plugin;

    public AccountListener(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        try {
            // Runs on an async login thread, so waiting here never blocks the main thread.
            plugin.economy().loadAccount(e.getUniqueId(), e.getName()).get(10, TimeUnit.SECONDS);
        } catch (Exception ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not load account for " + e.getName() + ": " + ex.getMessage());
            if (plugin.economy().settings().kickIfAccountUnavailable()) {
                e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, plugin.messages().get("general.login-refused"));
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        // Safety net: if the cache entry was lost (fast reconnect, kick-off disabled) load it again.
        if (plugin.economy().cachedBalance(id).isEmpty()) {
            plugin.economy().loadAccount(id, e.getPlayer().getName()).exceptionally(t -> {
                plugin.getLogger().warning("Account reload failed for " + e.getPlayer().getName() + ": " + t.getMessage());
                return 0L;
            });
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        plugin.payCommand().forget(id);
        // Delay slightly: a very fast reconnect must not lose the freshly loaded entry.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (Bukkit.getPlayer(id) == null) {
                plugin.economy().unload(id);
            }
        }, 40L);
    }
}
