package com.centricxmc.ultimate.database;

import java.sql.SQLException;

/** One forward-only schema step. Never edit a released migration; add a new one instead. */
public record Migration(int version, String name, Step step) {

    @FunctionalInterface
    public interface Step {
        void apply(MigrationContext ctx) throws SQLException;
    }
}
