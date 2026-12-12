package com.centricxmc.ultimate.menu;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;

/** Protects every {@link Menu}: nothing can be moved, dragged or shift-clicked; clicks are rate limited. */
public final class MenuListener implements Listener {
    private final IntSupplier cooldownMillis;
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();

    public MenuListener(IntSupplier cooldownMillis) {
        this.cooldownMillis = cooldownMillis;
    }

    private static Menu menuOf(Inventory top) {
        return top.getHolder(false) instanceof Menu m ? m : null;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        Menu menu = menuOf(e.getView().getTopInventory());
        if (menu == null) {
            return;
        }
        e.setCancelled(true); // always: covers shift-click, number keys, double-click collect, drops
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) {
            return; // clicks in the player's own inventory are simply ignored
        }
        long now = System.nanoTime();
        Long last = lastClick.put(player.getUniqueId(), now);
        if (last != null && now - last < cooldownMillis.getAsInt() * 1_000_000L) {
            return;
        }
        menu.handle(player, e.getSlot(), e.getClick());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (menuOf(e.getView().getTopInventory()) != null) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        Menu menu = menuOf(e.getInventory());
        if (menu != null && e.getPlayer() instanceof Player p) {
            menu.onClose(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastClick.remove(e.getPlayer().getUniqueId()); // no memory leak
    }
}
