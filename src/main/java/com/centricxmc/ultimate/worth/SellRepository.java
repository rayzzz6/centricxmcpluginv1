package com.centricxmc.ultimate.worth;

import com.centricxmc.ultimate.database.Database;
import com.centricxmc.ultimate.database.Sql;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Sell history and per-category statistics. No Bukkit types.
 * {@link #record} is meant to run INSIDE the economy transaction (see EconomyService#deposit with a hook) so a
 * payout without history, or history without a payout, can never exist.
 */
public final class SellRepository {
    /** One item type sold in one sale. {@code multiplierMilli} 1250 = 1.25x. All money is in hundredths. */
    public record SellLine(String material, String category, int amount, long unitCents, int multiplierMilli,
                           long totalCents) {}

    public record SellRecord(long id, String batchRef, String material, String category, int amount, long unitCents,
                             int multiplierMilli, long totalCents, String source, long createdAt) {}

    public record CategoryStats(long items, long earnedCents) {}

    public record SellerRow(UUID uuid, String name, long items, long earnedCents) {}

    public record MaterialRow(String material, long items, long earnedCents) {}

    public record Totals(long sales, long items, long earnedCents) {}

    private final Database db;
    private final String history;
    private final String stats;
    private final String accounts;

    public SellRepository(Database db) {
        this.db = db;
        String prefix = db.settings().tablePrefix();
        this.history = prefix + "sell_history";
        this.stats = prefix + "sell_stats";
        this.accounts = prefix + "accounts";
    }

    /** Writes the history rows and updates the statistics. Runs on the database thread inside a transaction. */
    public void record(Connection c, UUID player, String playerName, String batchRef, List<SellLine> lines,
                       String source, long now) throws SQLException {
        for (SellLine l : lines) {
            Sql.update(c, "INSERT INTO " + history + " (batch_ref, uuid, name, material, category, amount, unit_price,"
                            + " multiplier_milli, total, source, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    batchRef, player.toString(), playerName, l.material(), l.category(), l.amount(), l.unitCents(),
                    l.multiplierMilli(), l.totalCents(), source, now);
            // Portable upsert: the database thread is single, so update-then-insert cannot race.
            int updated = Sql.update(c, "UPDATE " + stats + " SET items = items + ?, earned = earned + ?, updated_at = ?"
                    + " WHERE uuid = ? AND category = ?", (long) l.amount(), l.totalCents(), now, player.toString(), l.category());
            if (updated == 0) {
                Sql.update(c, "INSERT INTO " + stats + " (uuid, category, items, earned, updated_at) VALUES (?, ?, ?, ?, ?)",
                        player.toString(), l.category(), (long) l.amount(), l.totalCents(), now);
            }
        }
    }

    public CompletableFuture<List<SellRecord>> history(UUID player, int offset, int limit) {
        return db.submit(c -> Sql.query(c, "SELECT id, batch_ref, material, category, amount, unit_price, multiplier_milli,"
                        + " total, source, created_at FROM " + history + " WHERE uuid = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                rs -> new SellRecord(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5),
                        rs.getLong(6), rs.getInt(7), rs.getLong(8), rs.getString(9), rs.getLong(10)),
                player.toString(), limit, offset));
    }

    public CompletableFuture<Long> historyCount(UUID player) {
        return db.submit(c -> Sql.queryOne(c, "SELECT COUNT(*) FROM " + history + " WHERE uuid = ?",
                rs -> rs.getLong(1), player.toString()));
    }

    /** category id -> statistics for one player. */
    public CompletableFuture<Map<String, CategoryStats>> stats(UUID player) {
        return db.submit(c -> {
            Map<String, CategoryStats> out = new HashMap<>();
            Sql.query(c, "SELECT category, items, earned FROM " + stats + " WHERE uuid = ?",
                    rs -> out.put(rs.getString(1), new CategoryStats(rs.getLong(2), rs.getLong(3))), player.toString());
            return out;
        });
    }

    public CompletableFuture<List<SellerRow>> topSellers(int limit) {
        return db.submit(c -> Sql.query(c, "SELECT s.uuid, COALESCE(a.name, s.uuid), SUM(s.items), SUM(s.earned) FROM "
                        + stats + " s LEFT JOIN " + accounts + " a ON a.uuid = s.uuid GROUP BY s.uuid, a.name"
                        + " ORDER BY SUM(s.earned) DESC LIMIT ?",
                rs -> new SellerRow(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getLong(3), rs.getLong(4)), limit));
    }

    public CompletableFuture<List<MaterialRow>> topMaterials(int limit) {
        return db.submit(c -> Sql.query(c, "SELECT material, SUM(amount), SUM(total) FROM " + history
                        + " GROUP BY material ORDER BY SUM(total) DESC LIMIT ?",
                rs -> new MaterialRow(rs.getString(1), rs.getLong(2), rs.getLong(3)), limit));
    }

    public CompletableFuture<Totals> totals() {
        return db.submit(c -> {
            long sales = Sql.queryOne(c, "SELECT COUNT(DISTINCT batch_ref) FROM " + history, rs -> rs.getLong(1));
            Totals t = Sql.queryOne(c, "SELECT COALESCE(SUM(items), 0), COALESCE(SUM(earned), 0) FROM " + stats,
                    rs -> new Totals(sales, rs.getLong(1), rs.getLong(2)));
            return t;
        });
    }
}
