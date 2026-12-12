package com.centricxmc.ultimate.database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Asynchronous database access. ALL SQL runs on one dedicated thread that owns the single
 * JDBC connection, so statements are strictly ordered and never touch the server main thread.
 *
 * <p>Trade-off (intentional, documented): one writer thread keeps SQLite safe and keeps balance
 * updates race-free. It also means MySQL is serialized per server instance.
 */
public final class Database implements AutoCloseable {
    private final DatabaseSettings settings;
    private final Logger logger;
    private final ExecutorService executor;
    private Connection connection; // touched only on the DB thread
    private volatile boolean available;
    private volatile String lastError = "";
    private volatile int schemaVersion;

    private Database(DatabaseSettings settings, Logger logger) {
        this.settings = settings;
        this.logger = logger;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "CentricXMC-Database");
            t.setDaemon(false);
            return t;
        });
    }

    /** Opens the database and applies migrations. Blocks (startup only). */
    public static Database open(DatabaseSettings settings, List<Migration> migrations, Logger logger) throws SQLException {
        Database db = new Database(settings, logger);
        try {
            db.submit(c -> {
                db.migrate(c, migrations);
                return null;
            }).join();
        } catch (RuntimeException e) {
            db.close();
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof SQLException se) {
                throw se;
            }
            throw new SQLException("Database start-up failed: " + cause, cause);
        }
        return db;
    }

    private void migrate(Connection c, List<Migration> migrations) throws SQLException {
        MigrationRunner runner = new MigrationRunner(settings.dialect(), settings.tablePrefix(), migrations, logger);
        int pending = runner.pendingCount(c);
        int current = runner.currentVersion(c);
        if (pending > 0 && current > 0 && settings.backupBeforeMigration() && settings.dialect() == Dialect.SQLITE) {
            backupSqlite(c, current);
        }
        runner.migrate(c);
        schemaVersion = runner.currentVersion(c);
    }

    private void backupSqlite(Connection c, int fromVersion) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("PRAGMA wal_checkpoint(TRUNCATE)");
        }
        try {
            Files.createDirectories(settings.backupDirectory());
            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            Path target = settings.backupDirectory().resolve("pre-migration-v" + fromVersion + "-" + stamp + ".db");
            Files.copy(settings.sqliteFile(), target, StandardCopyOption.REPLACE_EXISTING);
            logger.info("Database backup written to " + target.getFileName());
        } catch (IOException e) {
            throw new SQLException("Could not back up the database before migrating: " + e.getMessage(), e);
        }
    }

    private Connection connectionOrReconnect() throws SQLException {
        if (connection != null && !connection.isClosed() && connection.isValid(2)) {
            return connection;
        }
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // already broken
            }
        }
        try {
            Class.forName(settings.dialect() == Dialect.SQLITE ? "org.sqlite.JDBC" : "com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("JDBC driver not found for " + settings.dialect(), e);
        }
        if (settings.dialect() == Dialect.SQLITE) {
            connection = DriverManager.getConnection(settings.jdbcUrl());
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA journal_mode=WAL");
                st.execute("PRAGMA synchronous=NORMAL");
                st.execute("PRAGMA foreign_keys=ON");
                st.execute("PRAGMA busy_timeout=5000");
            }
        } else {
            connection = DriverManager.getConnection(settings.jdbcUrl(), settings.mysqlUser(), settings.mysqlPassword());
        }
        return connection;
    }

    /** Runs work on the database thread. The returned future completes on that thread. */
    public <T> CompletableFuture<T> submit(SqlWork<T> work) {
        CompletableFuture<T> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    T result = work.run(connectionOrReconnect());
                    available = true;
                    future.complete(result);
                } catch (Throwable t) {
                    if (t instanceof SQLException) {
                        lastError = String.valueOf(t.getMessage());
                    }
                    if (!(t instanceof SQLException) || isConnectionProblem((SQLException) t)) {
                        available = false;
                    }
                    future.completeExceptionally(t);
                }
            });
        } catch (RejectedExecutionException e) {
            future.completeExceptionally(e);
        }
        return future;
    }

    private boolean isConnectionProblem(SQLException e) {
        String state = e.getSQLState();
        return state != null && state.startsWith("08");
    }

    /** Runs work inside a transaction: commit on success, rollback on any failure. */
    public <T> CompletableFuture<T> transaction(SqlWork<T> work) {
        return submit(c -> {
            boolean previous = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (Throwable t) {
                try {
                    c.rollback();
                } catch (SQLException rollbackFailure) {
                    logger.log(Level.WARNING, "Rollback failed", rollbackFailure);
                }
                throw t;
            } finally {
                c.setAutoCommit(previous);
            }
        });
    }

    /** Round-trip latency in milliseconds. */
    public CompletableFuture<Long> ping() {
        return submit(c -> {
            long start = System.nanoTime();
            try (Statement st = c.createStatement()) {
                st.execute("SELECT 1");
            }
            return (System.nanoTime() - start) / 1_000_000L;
        });
    }

    public DatabaseSettings settings() {
        return settings;
    }

    public boolean isAvailable() {
        return available;
    }

    public String lastError() {
        return lastError;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warning("Database queue did not drain in 10s; forcing shutdown.");
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        // The connection is only ever used on the (now finished) DB thread.
        try {
            if (connection != null) {
                connection.close();
            }
        } catch (SQLException ignored) {
            // shutting down
        }
        available = false;
    }
}
