package com.centricxmc.ultimate.database;

import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Append-only record of administrative actions. */
public final class AuditLog {
    private final Database db;
    private final String table;
    private final Logger logger;

    public AuditLog(Database db, Logger logger) {
        this.db = db;
        this.table = db.settings().tablePrefix() + "audit_log";
        this.logger = logger;
    }

    public void log(UUID actor, String actorName, String action, String target, String details) {
        long now = System.currentTimeMillis();
        db.submit(c -> Sql.update(c,
                "INSERT INTO " + table + " (actor_uuid, actor_name, action, target, details, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                actor == null ? null : actor.toString(), cut(actorName, 32), cut(action, 64), cut(target, 64),
                cut(details, 500), now)).exceptionally(t -> {
            logger.log(Level.WARNING, "Could not write audit entry (" + action + "): " + t.getMessage());
            return 0;
        });
    }

    private static String cut(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
