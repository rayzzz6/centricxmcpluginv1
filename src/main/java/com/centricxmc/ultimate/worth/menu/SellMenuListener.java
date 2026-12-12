package com.centricxmc.ultimate.worth.menu;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/**
 * Protects the button row of {@link SellMenu} and lets items move freely in the input area.
 * Shift-clicking from the player inventory only ever lands in the input rows because every button slot is occupied.
 */
public final class SellMenuListener implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof SellMenu menu)) {
            return;
        }
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
            e.setCancelled(true); // double-click "collect" could pull button items onto the cursor
            return;
        }
        int raw = e.getRawSlot();
        if (raw >= SellMenu.INPUT_SLOTS && raw < 54) {
            e.setCancelled(true);
            menu.button(player, raw);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof SellMenu)) {
            return;
        }
        for (int raw : e.getRawSlots()) {
            if (raw >= SellMenu.INPUT_SLOTS && raw < 54) {
                e.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder(false) instanceof SellMenu menu && e.getPlayer() instanceof Player player) {
            menu.closed(player);
        }
    }
}
