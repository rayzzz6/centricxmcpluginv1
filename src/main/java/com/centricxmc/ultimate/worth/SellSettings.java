package com.centricxmc.ultimate.worth;

import java.util.Set;

/** Validated contents of sell.yml. */
public record SellSettings(
        Mode mode,
        boolean sellAllConfirm,
        boolean sellAllIncludeHotbar,
        Set<String> sellAllExcluded,
        boolean sellHandAllArgument,
        Multipliers multipliers,
        ShopSync shopSync,
        int historyPageSize,
        int topEntries) {

    /** How the /sell menu pays out. */
    public enum Mode { CONFIRM, CLOSE }

    /** What to do when a shop sell-price differs from worth.yml. */
    public enum ShopSync { WARN, USE_WORTH }

    public static SellSettings defaults() {
        return new SellSettings(Mode.CONFIRM, true, true, Set.of(), true, Multipliers.none(), ShopSync.WARN, 45, 10);
    }
}
