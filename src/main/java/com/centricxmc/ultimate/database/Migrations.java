package com.centricxmc.ultimate.database;

import java.util.List;

/**
 * The complete, ordered schema history. Append new migrations at the end; never modify old ones.
 * (MySQL commits DDL implicitly, so a failed MySQL migration cannot be rolled back automatically.)
 */
public final class Migrations {
    private Migrations() {}

    public static List<Migration> all() {
        return List.of(
                new Migration(1, "economy_accounts_and_transactions", ctx -> {
                    ctx.exec("CREATE TABLE IF NOT EXISTS " + ctx.t("accounts") + " ("
                            + "uuid VARCHAR(36) NOT NULL PRIMARY KEY, "
                            + "name VARCHAR(32) NOT NULL, "
                            + "balance BIGINT NOT NULL, "
                            + "created_at BIGINT NOT NULL, "
                            + "updated_at BIGINT NOT NULL)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("accounts") + "_name ON " + ctx.t("accounts") + " (name)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("accounts") + "_balance ON " + ctx.t("accounts") + " (balance)");
                    ctx.exec("CREATE TABLE IF NOT EXISTS " + ctx.t("transactions") + " ("
                            + "id " + ctx.dialect().autoIncrementPk() + ", "
                            + "ref VARCHAR(64) NOT NULL, "
                            + "type VARCHAR(32) NOT NULL, "
                            + "from_uuid VARCHAR(36) NULL, "
                            + "to_uuid VARCHAR(36) NULL, "
                            + "amount BIGINT NOT NULL, "
                            + "from_balance_after BIGINT NULL, "
                            + "to_balance_after BIGINT NULL, "
                            + "note VARCHAR(255) NULL, "
                            + "created_at BIGINT NOT NULL)");
                    ctx.exec("CREATE UNIQUE INDEX uq_" + ctx.t("transactions") + "_ref ON " + ctx.t("transactions") + " (ref)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("transactions") + "_from ON " + ctx.t("transactions") + " (from_uuid)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("transactions") + "_to ON " + ctx.t("transactions") + " (to_uuid)");
                }),
                new Migration(2, "audit_log", ctx -> {
                    ctx.exec("CREATE TABLE IF NOT EXISTS " + ctx.t("audit_log") + " ("
                            + "id " + ctx.dialect().autoIncrementPk() + ", "
                            + "actor_uuid VARCHAR(36) NULL, "
                            + "actor_name VARCHAR(32) NOT NULL, "
                            + "action VARCHAR(64) NOT NULL, "
                            + "target VARCHAR(64) NULL, "
                            + "details VARCHAR(500) NULL, "
                            + "created_at BIGINT NOT NULL)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("audit_log") + "_created ON " + ctx.t("audit_log") + " (created_at)");
                }),
                new Migration(3, "sell_history_and_stats", ctx -> {
                    ctx.exec("CREATE TABLE IF NOT EXISTS " + ctx.t("sell_history") + " ("
                            + "id " + ctx.dialect().autoIncrementPk() + ", "
                            + "batch_ref VARCHAR(64) NOT NULL, "
                            + "uuid VARCHAR(36) NOT NULL, "
                            + "name VARCHAR(32) NOT NULL, "
                            + "material VARCHAR(64) NOT NULL, "
                            + "category VARCHAR(32) NOT NULL, "
                            + "amount INT NOT NULL, "
                            + "unit_price BIGINT NOT NULL, "
                            + "multiplier_milli INT NOT NULL, "
                            + "total BIGINT NOT NULL, "
                            + "source VARCHAR(16) NOT NULL, "
                            + "created_at BIGINT NOT NULL)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("sell_history") + "_uuid ON " + ctx.t("sell_history") + " (uuid, id)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("sell_history") + "_material ON " + ctx.t("sell_history") + " (material)");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("sell_history") + "_batch ON " + ctx.t("sell_history") + " (batch_ref)");
                    ctx.exec("CREATE TABLE IF NOT EXISTS " + ctx.t("sell_stats") + " ("
                            + "uuid VARCHAR(36) NOT NULL, "
                            + "category VARCHAR(32) NOT NULL, "
                            + "items BIGINT NOT NULL, "
                            + "earned BIGINT NOT NULL, "
                            + "updated_at BIGINT NOT NULL, "
                            + "PRIMARY KEY (uuid, category))");
                    ctx.exec("CREATE INDEX idx_" + ctx.t("sell_stats") + "_earned ON " + ctx.t("sell_stats") + " (earned)");
                })
        );
    }
}
