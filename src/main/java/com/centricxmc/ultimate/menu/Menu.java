package com.centricxmc.ultimate.menu;

import java.util.HashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;

/**
 * Base class for every CentricXMC inventory menu. The holder is the menu itself, so the listener can
 * recognise our inventories reliably (never by title). Items can never be taken out of a menu.
 * Menus must only be opened/refreshed on the main thread.
 */
public abstract class Menu implements InventoryHolder {
    private final Inventory inventory;
    private final int size;
    private final Map<Integer, MenuAction> actions = new HashMap<>();

    protected Menu(Component title, int size) {
        if (size < 9 || size > 54 || size % 9 != 0) {
            throw new IllegalArgumentException("Menu size must be 9..54 and a multiple of 9, got " + size);
        }
        this.size = size;
        this.inventory = Bukkit.createInventory(this, size, title);
    }

    /** Fills the inventory. Called on open and on every refresh. */
    protected abstract void build();

    public void open(Player player) {
        refresh();
        player.openInventory(inventory);
    }

    /** Re-renders in place (no flicker: contents are replaced, the window stays open). */
    public void refresh() {
        inventory.clear();
        actions.clear();
        build();
    }

    protected final void set(int slot, ItemStack icon, MenuAction action) {
        if (slot < 0 || slot >= size) {
            return;
        }
        inventory.setItem(slot, icon);
        if (action != null) {
            actions.put(slot, action);
        } else {
            actions.remove(slot);
        }
    }

    /** Fills every still-empty slot with the given filler (no-op for AIR/null). */
    protected final void fillEmpty(ItemStack filler) {
        if (filler == null || filler.getType() == Material.AIR) {
            return;
        }
        for (int i = 0; i < size; i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler);
            }
        }
    }

    protected final int size() {
        return size;
    }

    final void handle(Player player, int slot, ClickType type) {
        MenuAction a = actions.get(slot);
        if (a != null) {
            a.click(player, type);
        }
    }

    /** Called when a player closes this menu (also when another menu replaces it). */
    public void onClose(Player player) {}

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
