package com.centricxmc.ultimate.shop;

import java.util.List;
import org.bukkit.Material;

public record ShopCategory(
        String id,
        boolean enabled,
        String displayName,
        Material material,
        int slot,
        List<String> lore,
        String permission,
        String title,
        int size,
        List<ShopItem> items) {

    public int pages() {
        return items.stream().mapToInt(ShopItem::page).max().orElse(1);
    }

    public List<ShopItem> itemsOnPage(int page) {
        return items.stream().filter(i -> i.page() == page && i.enabled()).toList();
    }

    public java.util.Optional<ShopItem> item(String itemId) {
        return items.stream().filter(i -> i.id().equalsIgnoreCase(itemId)).findFirst();
    }
}
