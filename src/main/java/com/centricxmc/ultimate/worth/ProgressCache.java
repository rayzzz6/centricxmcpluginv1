package com.centricxmc.ultimate.worth;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Per-category lifetime sell earnings of ONLINE players, so selling never waits for the database to read them. */
public final class ProgressCache {
    private final ConcurrentMap<UUID, Map<String, Long>> data = new ConcurrentHashMap<>();

    public boolean isLoaded(UUID id) {
        return data.containsKey(id);
    }

    public void put(UUID id, Map<String, SellRepository.CategoryStats> stats) {
        Map<String, Long> earned = new ConcurrentHashMap<>();
        stats.forEach((cat, s) -> earned.put(cat, s.earnedCents()));
        data.put(id, earned);
    }

    public long earned(UUID id, String category) {
        Map<String, Long> m = data.get(id);
        return m == null ? 0L : m.getOrDefault(category, 0L);
    }

    /** Snapshot copy (category id -> earned hundredths) or an empty map. */
    public Map<String, Long> snapshot(UUID id) {
        Map<String, Long> m = data.get(id);
        return m == null ? Map.of() : new HashMap<>(m);
    }

    public void add(UUID id, String category, long earnedCents) {
        Map<String, Long> m = data.get(id);
        if (m != null) {
            m.merge(category, earnedCents, Long::sum);
        }
    }

    public void remove(UUID id) {
        data.remove(id);
    }

    /** Drops entries of players that are not online (prevents leaks). Returns how many were removed. */
    public int sweep(Set<UUID> online) {
        int before = data.size();
        data.keySet().removeIf(id -> !online.contains(id));
        return before - data.size();
    }

    public int size() {
        return data.size();
    }
}
