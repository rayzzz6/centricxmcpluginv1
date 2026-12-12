package com.centricxmc.ultimate.spawn;

import com.centricxmc.ultimate.CentricXMCPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class SpawnListener implements Listener {
    private final CentricXMCPlugin plugin;

    public SpawnListener(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        SpawnSettings s = plugin.spawn().settings();
        if (s == null) {
            return;
        }
        Player p = e.getPlayer();
        boolean send = s.teleportEveryJoin() || (s.teleportFirstJoin() && !p.hasPlayedBefore());
        if (send) {
            // one tick later so the join process has finished
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    plugin.spawn().teleport(p);
                }
            }, 1L);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        SpawnSettings s = plugin.spawn().settings();
        if (s == null || !s.teleportOnRespawn() || e.isBedSpawn() || e.isAnchorSpawn()) {
            return;
        }
        Location l = plugin.spawn().location();
        if (l != null) {
            e.setRespawnLocation(l);
        }
    }

    private boolean protectedFor(Player p) {
        SpawnSettings s = plugin.spawn().settings();
        return s != null && s.protect() && plugin.spawn().isSpawnWorld(p.getWorld()) && !p.hasPermission("centricxmc.spawn.build");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (protectedFor(e.getPlayer())) {
            e.setCancelled(true);
            plugin.messages().send(e.getPlayer(), "spawn.protected");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (protectedFor(e.getPlayer())) {
            e.setCancelled(true);
            plugin.messages().send(e.getPlayer(), "spawn.protected");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (protectedFor(e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        SpawnSettings s = plugin.spawn().settings();
        if (s != null && s.protect() && plugin.spawn().isSpawnWorld(e.getLocation().getWorld())) {
            e.blockList().clear();
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        SpawnSettings s = plugin.spawn().settings();
        if (s != null && s.protect() && plugin.spawn().isSpawnWorld(e.getBlock().getWorld())) {
            e.blockList().clear();
        }
    }
}
