package com.centricxmc.ultimate.worth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Immutable lookup of item values (material name -> price per item, in hundredths) grouped into categories.
 * Contains no Bukkit types: materials are plain names such as {@code WHEAT}, so the table is unit-testable.
 * Built from worth.yml by {@link WorthLoader}.
 */
public final class WorthTable {
    /** One priced item. {@code cents} is always &gt; 0. */
    public record Entry(String material, String category, long cents) {}

    /** A category as shown in the worth browser and the progress menu. */
    public record Category(String id, String displayName, String icon) {}

    private static final WorthTable EMPTY = new WorthTable(List.of(), Map.of());

    private final List<Category> categories;
    private final Map<String, Entry> entries;

    public WorthTable(List<Category> categories, Map<String, Entry> entries) {
        this.categories = List.copyOf(categories);
        this.entries = Collections.unmodifiableMap(new LinkedHashMap<>(entries));
    }

    public static WorthTable empty() {
        return EMPTY;
    }

    /** Price entry for a material name (case-insensitive) or {@code null} when it cannot be sold. */
    public Entry get(String material) {
        return material == null ? null : entries.get(material.toUpperCase(Locale.ROOT));
    }

    public List<Category> categories() {
        return categories;
    }

    public Category category(String id) {
        if (id == null) {
            return null;
        }
        for (Category c : categories) {
            if (c.id().equalsIgnoreCase(id)) {
                return c;
            }
        }
        return null;
    }

    /** Position of the category in worth.yml (used for sorting); unknown categories sort last. */
    public int categoryIndex(String id) {
        for (int i = 0; i < categories.size(); i++) {
            if (categories.get(i).id().equalsIgnoreCase(id)) {
                return i;
            }
        }
        return Integer.MAX_VALUE;
    }

    /** All entries in file order. */
    public List<Entry> all() {
        return new ArrayList<>(entries.values());
    }

    public List<Entry> inCategory(String id) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (e.category().equalsIgnoreCase(id)) {
                out.add(e);
            }
        }
        return out;
    }

    public int size() {
        return entries.size();
    }
}
