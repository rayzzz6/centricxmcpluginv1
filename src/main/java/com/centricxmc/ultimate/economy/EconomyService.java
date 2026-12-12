package com.centricxmc.ultimate.economy;

import com.centricxmc.ultimate.database.Database;
import com.centricxmc.ultimate.database.Sql;
import com.centricxmc.ultimate.database.SqlWork;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Balance storage and ledger. Contains no Bukkit types.
 *
 * <ul>
 *   <li>Every change runs in ONE database transaction on the database thread (never the main thread).</li>
 *   <li>Every ledger entry has a unique {@code ref}; re-submitting a ref is rejected as DUPLICATE.</li>
 *   <li>Online players are cached for instant reads; the database stays authoritative (write-through).</li>
 * </ul>
 */
public final class EconomyService {
    private static final class Cached {
        volatile String name;
        volatile long balance;

        Cached(String name, long balance) {
            this.name = name;
            this.balance = balance;
        }
    }

    private final Database db;
    private final Logger logger;
    private final String accounts;
    private final String transactions;
    private volatile EconomySettings settings;
    private final ConcurrentMap<UUID, Cached> cache = new ConcurrentHashMap<>();

    private volatile long topFetchedAt;
    private volatile List<AccountInfo> topCache = List.of();

    public EconomyService(Database db, EconomySettings settings, Logger logger) {
        this.db = db;
        this.logger = logger;
        this.settings = settings;
        this.accounts = db.settings().tablePrefix() + "accounts";
        this.transactions = db.settings().tablePrefix() + "transactions";
    }

    public EconomySettings settings() {
        return settings;
    }

    public void updateSettings(EconomySettings settings) {
        this.settings = settings;
    }

    public String format(long cents) {
        return settings.format(cents);
    }

    // ------------------------------------------------------------------ accounts

    /** Loads (or creates) the account and caches it. Safe to call from an async thread. */
    public CompletableFuture<Long> loadAccount(UUID id, String name) {
        final long start = settings.startingBalance();
        return db.transaction(c -> {
            long now = System.currentTimeMillis();
            int inserted = Sql.update(c, db.settings().dialect().insertIgnore() + " " + accounts
                    + " (uuid, name, balance, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                    id.toString(), name, start, now, now);
            Long balance = selectBalance(c, id);
            if (balance == null) {
                throw new SQLException("Account row missing after insert for " + id);
            }
            if (inserted == 1 && start > 0) {
                insertLedger(c, "start:" + id, TxType.STARTING, null, id, start, null, start, "Starting balance", now);
            }
            Sql.update(c, "UPDATE " + accounts + " SET name = ?, updated_at = ? WHERE uuid = ? AND name <> ?",
                    name, now, id.toString(), name);
            return balance;
        }).thenApply(balance -> {
            cache.put(id, new Cached(name, balance));
            return balance;
        });
    }

    public void unload(UUID id) {
        cache.remove(id);
    }

    /** Drops cached accounts of players that are not online (call periodically; prevents leaks). */
    public int sweep(Set<UUID> online) {
        int before = cache.size();
        cache.keySet().removeIf(id -> !online.contains(id));
        return before - cache.size();
    }

    public int cachedAccounts() {
        return cache.size();
    }

    /** Instant read for online players; empty if not cached. */
    public Optional<Long> cachedBalance(UUID id) {
        Cached c = cache.get(id);
        return c == null ? Optional.empty() : Optional.of(c.balance);
    }

    /** Balance from cache or database; empty if the account does not exist. */
    public CompletableFuture<Optional<Long>> balanceOf(UUID id) {
        Cached c = cache.get(id);
        if (c != null) {
            return CompletableFuture.completedFuture(Optional.of(c.balance));
        }
        return db.submit(conn -> Optional.ofNullable(selectBalance(conn, id)));
    }

    public CompletableFuture<Optional<AccountInfo>> findByName(String name) {
        return db.submit(c -> Optional.ofNullable(Sql.queryOne(c,
                "SELECT uuid, name, balance FROM " + accounts + " WHERE LOWER(name) = LOWER(?) ORDER BY updated_at DESC",
                rs -> new AccountInfo(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getLong(3)), name)));
    }

    // ------------------------------------------------------------------ operations

    public CompletableFuture<TxResult> deposit(UUID to, long amount, TxType type, String note) {
        return deposit(to, amount, type, note, newRef());
    }

    public CompletableFuture<TxResult> deposit(UUID to, long amount, TxType type, String note, String ref) {
        return execute(null, to, amount, type, note, ref, null);
    }

    /**
     * Deposit whose {@code sameTransaction} work (e.g. writing sell history) runs inside the SAME database
     * transaction as the balance change and ledger entry: either everything is stored or nothing is.
     * The work is not run for a duplicate ref or a failed validation.
     */
    public CompletableFuture<TxResult> deposit(UUID to, long amount, TxType type, String note, String ref,
                                               SqlWork<Void> sameTransaction) {
        return execute(null, to, amount, type, note, ref, sameTransaction);
    }

    public CompletableFuture<TxResult> withdraw(UUID from, long amount, TxType type, String note) {
        return withdraw(from, amount, type, note, newRef());
    }

    public CompletableFuture<TxResult> withdraw(UUID from, long amount, TxType type, String note, String ref) {
        return execute(from, null, amount, type, note, ref, null);
    }

    public CompletableFuture<TxResult> transfer(UUID from, UUID to, long amount, TxType type, String note) {
        return execute(from, to, amount, type, note, newRef(), null);
    }

    public static String newRef() {
        return UUID.randomUUID().toString();
    }

    private CompletableFuture<TxResult> execute(UUID from, UUID to, long amount, TxType type, String note, String ref,
                                                SqlWork<Void> sameTransaction) {
        if (amount <= 0) {
            return CompletableFuture.completedFuture(TxResult.failure(TxResult.Status.INVALID_AMOUNT));
        }
        if (ref == null || ref.isEmpty() || ref.length() > 64) {
            return CompletableFuture.completedFuture(TxResult.failure(TxResult.Status.INVALID_AMOUNT));
        }
        final long max = settings.maxBalance();
        return db.transaction(c -> {
            long now = System.currentTimeMillis();
            if (Sql.queryOne(c, "SELECT 1 FROM " + transactions + " WHERE ref = ?", rs -> 1, ref) != null) {
                return TxResult.failure(TxResult.Status.DUPLICATE);
            }
            // Validate first so nothing is written when a rule fails.
            if (from != null) {
                Long fromBal = selectBalance(c, from);
                if (fromBal == null) {
                    return TxResult.failure(TxResult.Status.ACCOUNT_NOT_FOUND);
                }
                if (fromBal < amount) {
                    return TxResult.failure(TxResult.Status.INSUFFICIENT_FUNDS);
                }
            }
            if (to != null) {
                Long toBal = selectBalance(c, to);
                if (toBal == null) {
                    return TxResult.failure(TxResult.Status.ACCOUNT_NOT_FOUND);
                }
                if (toBal > max - amount) {
                    return TxResult.failure(TxResult.Status.BALANCE_LIMIT);
                }
            }
            // Guarded updates (the WHERE clause protects even if another process shares the database).
            if (from != null && Sql.update(c, "UPDATE " + accounts + " SET balance = balance - ?, updated_at = ? WHERE uuid = ? AND balance >= ?",
                    amount, now, from.toString(), amount) != 1) {
                c.rollback();
                return TxResult.failure(TxResult.Status.INSUFFICIENT_FUNDS);
            }
            if (to != null && Sql.update(c, "UPDATE " + accounts + " SET balance = balance + ?, updated_at = ? WHERE uuid = ? AND balance <= ?",
                    amount, now, to.toString(), max - amount) != 1) {
                c.rollback();
                return TxResult.failure(TxResult.Status.BALANCE_LIMIT);
            }
            Long fromAfter = from == null ? null : selectBalance(c, from);
            Long toAfter = to == null ? null : selectBalance(c, to);
            insertLedger(c, ref, type, from, to, amount, fromAfter, toAfter, note, now);
            if (sameTransaction != null) {
                sameTransaction.run(c); // any failure here rolls back the balance change and the ledger entry too
            }
            return new TxResult(TxResult.Status.SUCCESS, fromAfter == null ? 0L : fromAfter, toAfter == null ? 0L : toAfter);
        }).handle((result, error) -> {
            if (error != null) {
                if (isDuplicate(error)) {
                    return TxResult.failure(TxResult.Status.DUPLICATE);
                }
                logger.log(Level.SEVERE, "Economy transaction failed (" + type.id() + ", ref " + ref + ")", unwrap(error));
                return TxResult.failure(TxResult.Status.DATABASE_ERROR);
            }
            if (result.success()) {
                if (from != null) {
                    updateCache(from, result.fromBalanceAfter());
                }
                if (to != null) {
                    updateCache(to, result.toBalanceAfter());
                }
                topFetchedAt = 0L; // leaderboard is now stale
            }
            return result;
        });
    }

    /** Sets a balance exactly (administration). */
    public CompletableFuture<TxResult> setBalance(UUID id, long newBalance, String note) {
        if (newBalance < 0 || newBalance > settings.maxBalance()) {
            return CompletableFuture.completedFuture(TxResult.failure(TxResult.Status.BALANCE_LIMIT));
        }
        String ref = newRef();
        return db.transaction(c -> {
            long now = System.currentTimeMillis();
            Long old = selectBalance(c, id);
            if (old == null) {
                return TxResult.failure(TxResult.Status.ACCOUNT_NOT_FOUND);
            }
            Sql.update(c, "UPDATE " + accounts + " SET balance = ?, updated_at = ? WHERE uuid = ?", newBalance, now, id.toString());
            insertLedger(c, ref, TxType.ADMIN_SET, null, id, newBalance, null, newBalance,
                    (note == null ? "" : note + " ") + "(was " + old + ")", now);
            return new TxResult(TxResult.Status.SUCCESS, 0L, newBalance);
        }).handle((result, error) -> {
            if (error != null) {
                logger.log(Level.SEVERE, "Setting balance failed", unwrap(error));
                return TxResult.failure(TxResult.Status.DATABASE_ERROR);
            }
            if (result.success()) {
                updateCache(id, newBalance);
                topFetchedAt = 0L;
            }
            return result;
        });
    }

    private void updateCache(UUID id, long balance) {
        Cached c = cache.get(id);
        if (c != null) {
            c.balance = balance;
        }
    }

    // ------------------------------------------------------------------ queries

    /** Top balances, cached for {@code baltop-cache-seconds}. */
    public CompletableFuture<List<AccountInfo>> top(int offset, int limit) {
        long ttl = settings.baltopCacheSeconds() * 1000L;
        if (offset == 0 && System.currentTimeMillis() - topFetchedAt < ttl && topCache.size() >= limit) {
            return CompletableFuture.completedFuture(topCache.subList(0, limit));
        }
        return db.submit(c -> Sql.query(c,
                "SELECT uuid, name, balance FROM " + accounts + " ORDER BY balance DESC, name ASC LIMIT ? OFFSET ?",
                rs -> new AccountInfo(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getLong(3)), limit, offset))
                .thenApply(list -> {
                    if (offset == 0) {
                        topCache = List.copyOf(list);
                        topFetchedAt = System.currentTimeMillis();
                    }
                    return list;
                });
    }

    public CompletableFuture<List<TxRecord>> history(UUID id, int offset, int limit) {
        return db.submit(c -> Sql.query(c,
                "SELECT id, ref, type, from_uuid, to_uuid, amount, note, created_at FROM " + transactions
                        + " WHERE from_uuid = ? OR to_uuid = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                rs -> new TxRecord(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getString(4) == null ? null : UUID.fromString(rs.getString(4)),
                        rs.getString(5) == null ? null : UUID.fromString(rs.getString(5)),
                        rs.getLong(6), rs.getString(7), rs.getLong(8)),
                id.toString(), id.toString(), limit, offset));
    }

    public CompletableFuture<Long> countAccounts() {
        return db.submit(c -> Sql.queryOne(c, "SELECT COUNT(*) FROM " + accounts, rs -> rs.getLong(1)));
    }

    public CompletableFuture<EconomyStats> stats() {
        return db.submit(c -> {
            long count = Sql.queryOne(c, "SELECT COUNT(*) FROM " + accounts, rs -> rs.getLong(1));
            // Summed in Java as BigInteger so a huge economy can never overflow SQL integer math.
            BigInteger total = BigInteger.ZERO;
            for (long b : Sql.query(c, "SELECT balance FROM " + accounts, rs -> rs.getLong(1))) {
                total = total.add(BigInteger.valueOf(b));
            }
            long tx = Sql.queryOne(c, "SELECT COUNT(*) FROM " + transactions, rs -> rs.getLong(1));
            return new EconomyStats(count, total, tx);
        });
    }

    // ------------------------------------------------------------------ SQL helpers

    private Long selectBalance(Connection c, UUID id) throws SQLException {
        return Sql.queryOne(c, "SELECT balance FROM " + accounts + " WHERE uuid = ?", rs -> rs.getLong(1), id.toString());
    }

    private void insertLedger(Connection c, String ref, TxType type, UUID from, UUID to, long amount,
                              Long fromAfter, Long toAfter, String note, long now) throws SQLException {
        Sql.update(c, "INSERT INTO " + transactions
                        + " (ref, type, from_uuid, to_uuid, amount, from_balance_after, to_balance_after, note, created_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                ref, type.id(), from == null ? null : from.toString(), to == null ? null : to.toString(),
                amount, fromAfter, toAfter, note == null ? null : (note.length() > 255 ? note.substring(0, 255) : note), now);
    }

    private static Throwable unwrap(Throwable t) {
        return t instanceof java.util.concurrent.CompletionException && t.getCause() != null ? t.getCause() : t;
    }

    private static boolean isDuplicate(Throwable t) {
        Throwable root = unwrap(t);
        String msg = String.valueOf(root.getMessage()).toLowerCase();
        return root instanceof SQLException && (msg.contains("unique") || msg.contains("duplicate"));
    }
}
