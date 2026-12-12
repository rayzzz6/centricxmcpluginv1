package com.centricxmc.ultimate.database;

import java.nio.file.Path;
import java.util.Map;

/** Plain connection settings (no Bukkit types so the database layer can be tested stand-alone). */
public record DatabaseSettings(
        Dialect dialect,
        Path sqliteFile,
        String mysqlHost,
        int mysqlPort,
        String mysqlDatabase,
        String mysqlUser,
        String mysqlPassword,
        Map<String, String> mysqlProperties,
        String tablePrefix,
        boolean backupBeforeMigration,
        Path backupDirectory) {

    public String jdbcUrl() {
        if (dialect == Dialect.SQLITE) {
            return "jdbc:sqlite:" + sqliteFile.toAbsolutePath();
        }
        StringBuilder url = new StringBuilder("jdbc:mysql://")
                .append(mysqlHost).append(':').append(mysqlPort).append('/').append(mysqlDatabase);
        char sep = '?';
        for (Map.Entry<String, String> e : mysqlProperties.entrySet()) {
            url.append(sep).append(e.getKey()).append('=').append(e.getValue());
            sep = '&';
        }
        return url.toString();
    }

    public String describe() {
        return dialect == Dialect.SQLITE
                ? "SQLite (" + sqliteFile.getFileName() + ")"
                : "MySQL (" + mysqlHost + ":" + mysqlPort + "/" + mysqlDatabase + ")";
    }
}
