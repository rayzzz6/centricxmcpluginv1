package com.centricxmc.ultimate.worth;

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

/** Loads a player's sell progress before they join (async thread) and releases it after they leave. */
public final class WorthListener implements Listener {
    private final CentricXMCPlugin plugin;

    public WorthListener(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        if (e.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        try {
            // Async login thread: waiting here never blocks the main thread. A failure only delays selling.
            plugin.progress().put(e.getUniqueId(), plugin.sellRepository().stats(e.getUniqueId()).get(10, TimeUnit.SECONDS));
        } catch (Exception ex) {
            plugin.getLogger().log(Level.WARNING, "Could not load sell progress for " + e.getName() + ": " + ex.getMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        if (!plugin.progress().isLoaded(id)) {
            plugin.loadProgress(id); // safety net (fast reconnect, failed pre-login load)
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        // Delay slightly: a very fast reconnect must not lose the freshly loaded entry.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (Bukkit.getPlayer(id) == null) {
                plugin.progress().remove(id);
            }
        }, 40L);
    }
}
