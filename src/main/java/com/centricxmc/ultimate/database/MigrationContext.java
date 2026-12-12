package com.centricxmc.ultimate.database;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public final class MigrationContext {
    private final Connection connection;
    private final Dialect dialect;
    private final String prefix;

    MigrationContext(Connection connection, Dialect dialect, String prefix) {
        this.connection = connection;
        this.dialect = dialect;
        this.prefix = prefix;
    }

    public Dialect dialect() {
        return dialect;
    }

    /** Prefixed table name, e.g. {@code t("accounts")} -> {@code cxmc_accounts}. */
    public String t(String table) {
        return prefix + table;
    }

    public void exec(String sql) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute(sql);
        }
    }
}
