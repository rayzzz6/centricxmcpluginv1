package com.centricxmc.ultimate.menu;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

@FunctionalInterface
public interface MenuAction {
    void click(Player player, ClickType type);
}
