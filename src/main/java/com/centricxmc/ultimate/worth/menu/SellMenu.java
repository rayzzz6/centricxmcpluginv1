package com.centricxmc.ultimate.worth.menu;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.util.Text;
import com.centricxmc.ultimate.worth.SellService;
import com.centricxmc.ultimate.worth.SellSettings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * /sell: a drop-in menu. Rows 1-5 accept items; the bottom row holds the buttons. This is deliberately NOT a
 * {@link com.centricxmc.ultimate.menu.Menu} (those never let items in); {@link SellMenuListener} protects the
 * button row instead. Items are never lost: closing without selling hands everything back.
 */
public final class SellMenu implements InventoryHolder {
    public static final int INPUT_SLOTS = 45;
    private static final int INFO_SLOT = 45;
    private static final int CONFIRM_SLOT = 49;
    private static final int CANCEL_SLOT = 53;

    private final CentricXMCPlugin plugin;
    private final Inventory inventory;
    private boolean finished;
    private long lastButton;

    public SellMenu(CentricXMCPlugin plugin) {
        this.plugin = plugin;
        ConfigurationSection cfg = plugin.style().root().getConfigurationSection("sell-menu");
        this.inventory = Bukkit.createInventory(this, 54, Text.mm(cfg.getString("title", "<dark_gray>Place items here to sell")));
        var style = plugin.style();
        ItemStack filler = style.filler();
        for (int i = INPUT_SLOTS; i < 54; i++) {
            inventory.setItem(i, filler == null ? new ItemStack(Material.GRAY_STAINED_GLASS_PANE) : filler.clone());
        }
        boolean confirmMode = plugin.worth().settings().mode() == SellSettings.Mode.CONFIRM;
        inventory.setItem(INFO_SLOT, style.fromSection(cfg.getConfigurationSection(confirmMode ? "info-confirm" : "info-close"),
                Map.of(), "name", "lore"));
        if (confirmMode) {
            inventory.setItem(CONFIRM_SLOT, style.fromSection(cfg.getConfigurationSection("confirm"), Map.of(), "name", "lore"));
        }
        inventory.setItem(CANCEL_SLOT, style.fromSection(cfg.getConfigurationSection("cancel"), Map.of(), "name", "lore"));
    }

    public void open(Player p) {
        p.openInventory(inventory);
        plugin.sounds().play(p, "menu-open");
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    // ------------------------------------------------------------------ buttons (main thread)

    void button(Player p, int slot) {
        long now = System.nanoTime();
        if (now - lastButton < 250_000_000L) {
            return; // debounce double clicks
        }
        lastButton = now;
        if (finished) {
            return;
        }
        if (slot == CANCEL_SLOT) {
            finished = true;
            giveBack(p, takeInput());
            plugin.sounds().play(p, "menu-click");
            Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
        } else if (slot == CONFIRM_SLOT && plugin.worth().settings().mode() == SellSettings.Mode.CONFIRM) {
            confirm(p);
        }
    }

    /** Called by the listener when the inventory closes (player closed it, was kicked, or the plugin disables). */
    void closed(Player p) {
        if (finished) {
            return;
        }
        finished = true;
        if (plugin.worth().settings().mode() == SellSettings.Mode.CLOSE) {
            sellInput(p);
        } else {
            giveBack(p, takeInput());
        }
    }

    private void confirm(Player p) {
        if (plugin.sellService().isBusy(p)) {
            plugin.messages().send(p, "sell.busy");
            plugin.sounds().play(p, "menu-error");
            return;
        }
        if (!sellInput(p)) {
            return; // nothing sellable: the menu stays open
        }
        finished = true;
        Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
    }

    /**
     * Moves the sellable items out of the menu and starts the sale; everything else goes straight back to the
     * player. Returns false when there was nothing to sell.
     */
    private boolean sellInput(Player p) {
        SellService service = plugin.sellService();
        Map<Material, Integer> items = new LinkedHashMap<>();
        List<ItemStack> rejected = new ArrayList<>();
        for (ItemStack s : takeInput()) {
            if (service.isSellable(s)) {
                items.merge(s.getType(), s.getAmount(), Integer::sum);
            } else {
                rejected.add(s);
            }
        }
        if (!rejected.isEmpty()) {
            giveBack(p, rejected);
            plugin.messages().send(p, "sell.menu-returned", "count", String.valueOf(rejected.size()));
        }
        if (items.isEmpty()) {
            plugin.messages().send(p, "sell.nothing");
            plugin.sounds().play(p, "menu-error");
            return false;
        }
        service.sellRemoved(p, items, null);
        return true;
    }

    private List<ItemStack> takeInput() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < INPUT_SLOTS; i++) {
            ItemStack s = inventory.getItem(i);
            if (s != null && s.getType() != Material.AIR) {
                out.add(s);
                inventory.setItem(i, null);
            }
        }
        return out;
    }

    private static void giveBack(Player p, List<ItemStack> stacks) {
        for (ItemStack s : stacks) {
            p.getInventory().addItem(s).values().forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest));
        }
    }
}
