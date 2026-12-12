package com.centricxmc.ultimate.economy;

/**
 * Transaction category stored with every ledger entry. A record (not an enum) so future modules
 * (keys, kits, auction house, orders ...) can declare their own types without editing this file.
 */
public record TxType(String id) {
    public static final TxType STARTING = new TxType("STARTING");
    public static final TxType PAY = new TxType("PAY");
    public static final TxType ADMIN_GIVE = new TxType("ADMIN_GIVE");
    public static final TxType ADMIN_TAKE = new TxType("ADMIN_TAKE");
    public static final TxType ADMIN_SET = new TxType("ADMIN_SET");
    public static final TxType SHOP_BUY = new TxType("SHOP_BUY");
    public static final TxType SHOP_SELL = new TxType("SHOP_SELL");
    public static final TxType REFUND = new TxType("REFUND");

    public TxType {
        if (id == null || !id.matches("[A-Z0-9_]{1,32}")) {
            throw new IllegalArgumentException("Invalid transaction type id: " + id);
        }
    }
}
