package com.centricxmc.ultimate.database;

/** SQL differences between the supported databases. Everything else is kept portable. */
public enum Dialect {
    SQLITE("INTEGER PRIMARY KEY AUTOINCREMENT", "INSERT OR IGNORE INTO"),
    MYSQL("BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY", "INSERT IGNORE INTO");

    private final String autoIncrementPk;
    private final String insertIgnore;

    Dialect(String autoIncrementPk, String insertIgnore) {
        this.autoIncrementPk = autoIncrementPk;
        this.insertIgnore = insertIgnore;
    }

    /** Column definition for an auto-incrementing primary key, e.g. {@code id <this>}. */
    public String autoIncrementPk() {
        return autoIncrementPk;
    }

    /** Statement prefix for "insert, silently skip on duplicate key". */
    public String insertIgnore() {
        return insertIgnore;
    }
}
