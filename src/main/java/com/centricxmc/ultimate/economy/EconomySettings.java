package com.centricxmc.ultimate.economy;

/** Runtime economy options (all money values in hundredths). Loaded from economy.yml. */
public record EconomySettings(
        long startingBalance,
        long maxBalance,
        long minPayment,
        long payCooldownMillis,
        String currencySymbol,
        boolean compactFormat,
        int baltopCacheSeconds,
        int baltopPageSize,
        int historyPageSize,
        boolean kickIfAccountUnavailable) {

    public String format(long cents) {
        return compactFormat ? Money.formatCompact(cents, currencySymbol) : Money.formatFull(cents, currencySymbol);
    }
}
