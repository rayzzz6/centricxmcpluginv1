package com.centricxmc.ultimate.shop;

import com.centricxmc.ultimate.util.Items;
import com.centricxmc.ultimate.util.Text;
import java.util.List;
import org.bukkit.Material;

/** One shop entry. Prices are in hundredths. {@code buyPrice <= 0} means "not for sale". */
public record ShopItem(
        String categoryId,
        String id,
        Material material,
        String displayName,
        List<String> lore,
        int slot,
        int page,
        long buyPrice,
        boolean sellEnabled,
        long sellPrice,
        int maxPurchase,
        String permission,
        boolean enabled) {

    public boolean buyable() {
        return enabled && buyPrice > 0;
    }

    public boolean sellable() {
        return enabled && sellEnabled && sellPrice > 0;
    }

    /** Plain-text name for chat messages. */
    public String plainName() {
        return displayName == null || displayName.isBlank() ? Items.prettyName(material) : Text.strip(displayName);
    }
}
