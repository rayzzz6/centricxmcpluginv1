package com.centricxmc.ultimate.database;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Applies pending {@link Migration}s in version order and records them in a schema table.
 * Existing data is never dropped by the runner. A database that is NEWER than this plugin
 * (unknown versions recorded) is refused rather than touched.
 */
public final class MigrationRunner {
    private final Dialect dialect;
    private final String prefix;
    private final List<Migration> migrations;
    private final Logger logger;

    public MigrationRunner(Dialect dialect, String prefix, List<Migration> migrations, Logger logger) {
        this.dialect = dialect;
        this.prefix = prefix;
        this.migrations = new ArrayList<>(migrations);
        this.migrations.sort(Comparator.comparingInt(Migration::version));
        Set<Integer> seen = new HashSet<>();
        for (Migration m : this.migrations) {
            if (!seen.add(m.version())) {
                throw new IllegalArgumentException("Duplicate migration version " + m.version());
            }
        }
        this.logger = logger;
    }

    public int latestVersion() {
        return migrations.isEmpty() ? 0 : migrations.get(migrations.size() - 1).version();
    }

    private String table() {
        return prefix + "schema_migrations";
    }

    private void ensureTable(Connection c) throws SQLException {
        try (var st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS " + table()
                    + " (version INT NOT NULL PRIMARY KEY, name VARCHAR(100) NOT NULL, applied_at BIGINT NOT NULL)");
        }
    }

    public Set<Integer> applied(Connection c) throws SQLException {
        ensureTable(c);
        return new HashSet<>(Sql.query(c, "SELECT version FROM " + table(), rs -> rs.getInt(1)));
    }

    /** Number of migrations that would be applied right now. */
    public int pendingCount(Connection c) throws SQLException {
        Set<Integer> done = applied(c);
        return (int) migrations.stream().filter(m -> !done.contains(m.version())).count();
    }

    public int currentVersion(Connection c) throws SQLException {
        return applied(c).stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    /** @return number of migrations applied. */
    public int migrate(Connection c) throws SQLException {
        Set<Integer> done = applied(c);
        int known = latestVersion();
        for (int v : done) {
            if (v > known) {
                throw new SQLException("Database schema version " + v + " is newer than this plugin supports ("
                        + known + "). Refusing to start so no data is damaged. Update the plugin or restore a backup.");
            }
        }
        int count = 0;
        for (Migration m : migrations) {
            if (done.contains(m.version())) {
                continue;
            }
            logger.info("Applying database migration " + m.version() + " (" + m.name() + ")");
            boolean prevAuto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                m.step().apply(new MigrationContext(c, dialect, prefix));
                Sql.update(c, "INSERT INTO " + table() + " (version, name, applied_at) VALUES (?, ?, ?)",
                        m.version(), m.name(), System.currentTimeMillis());
                c.commit();
                count++;
            } catch (SQLException | RuntimeException e) {
                try {
                    c.rollback();
                } catch (SQLException ignored) {
                    // original failure is more useful
                }
                throw e;
            } finally {
                c.setAutoCommit(prevAuto);
            }
        }
        return count;
    }
}
