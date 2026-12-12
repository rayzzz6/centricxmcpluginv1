package com.centricxmc.ultimate.worth;

/** Holds the currently active worth table and sell settings; swapped atomically on reload. */
public final class WorthManager {
    private record Snapshot(WorthTable table, SellSettings settings) {}

    private volatile Snapshot current = new Snapshot(WorthTable.empty(), SellSettings.defaults());

    public void apply(WorthTable table, SellSettings settings) {
        this.current = new Snapshot(table, settings);
    }

    public WorthTable table() {
        return current.table();
    }

    public SellSettings settings() {
        return current.settings();
    }

    public Multipliers multipliers() {
        return current.settings().multipliers();
    }
}
