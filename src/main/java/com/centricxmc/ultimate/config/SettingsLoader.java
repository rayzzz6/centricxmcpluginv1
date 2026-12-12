package com.centricxmc.ultimate.config;

import com.centricxmc.ultimate.database.Dialect;
import com.centricxmc.ultimate.database.DatabaseSettings;
import com.centricxmc.ultimate.economy.EconomySettings;
import com.centricxmc.ultimate.economy.Money;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Turns YAML into validated, immutable settings objects. */
public final class SettingsLoader {
    private SettingsLoader() {}

    public static DatabaseSettings database(YamlConfiguration y, Path dataFolder, ValidationReport r) {
        String f = "database.yml";
        String typeRaw = y.getString("type", "sqlite").toLowerCase(Locale.ROOT);
        Dialect dialect;
        switch (typeRaw) {
            case "sqlite" -> dialect = Dialect.SQLITE;
            case "mysql" -> dialect = Dialect.MYSQL;
            default -> {
                r.error(f, "type", "must be 'sqlite' or 'mysql' (got '" + typeRaw + "')");
                dialect = Dialect.SQLITE;
            }
        }
        String prefix = y.getString("table-prefix", "cxmc_");
        if (!prefix.matches("[a-z0-9_]{0,16}")) {
            r.error(f, "table-prefix", "only lowercase letters, digits and '_' (max 16) are allowed");
            prefix = "cxmc_";
        }
        String file = y.getString("sqlite.file", "data.db");
        if (!file.matches("[A-Za-z0-9_.-]{1,64}") || file.contains("..")) {
            r.error(f, "sqlite.file", "must be a plain file name without folders");
            file = "data.db";
        }
        int port = y.getInt("mysql.port", 3306);
        if (port < 1 || port > 65535) {
            r.error(f, "mysql.port", "must be 1-65535");
            port = 3306;
        }
        Map<String, String> props = new LinkedHashMap<>();
        ConfigurationSection ps = y.getConfigurationSection("mysql.properties");
        if (ps != null) {
            for (String k : ps.getKeys(false)) {
                props.put(k, String.valueOf(ps.get(k)));
            }
        }
        return new DatabaseSettings(dialect, dataFolder.resolve(file),
                y.getString("mysql.host", "127.0.0.1"), port,
                y.getString("mysql.database", "centricxmc"),
                y.getString("mysql.username", "root"),
                y.getString("mysql.password", ""),
                props, prefix,
                y.getBoolean("migrations.backup-before-migration", true),
                dataFolder.resolve("backups"));
    }

    public static EconomySettings economy(YamlConfiguration y, ValidationReport r) {
        String f = "economy.yml";
        long max = money(y, f, "max-balance", "1000000000000", 1, r);
        long start = money(y, f, "starting-balance", "1000", 0, r);
        if (start > max) {
            r.error(f, "starting-balance", "must not exceed max-balance");
            start = 0;
        }
        long minPay = money(y, f, "pay.minimum", "1", 0, r);
        long cooldown = Math.max(0, y.getLong("pay.cooldown-seconds", 3)) * 1000L;
        String symbol = y.getString("currency.symbol", "$");
        if (symbol.length() > 4) {
            r.error(f, "currency.symbol", "at most 4 characters");
            symbol = "$";
        }
        int cache = clamp(y.getInt("leaderboard.cache-seconds", 30), 0, 3600);
        int page = clamp(y.getInt("leaderboard.page-size", 10), 1, 50);
        int hist = clamp(y.getInt("history.page-size", 8), 1, 50);
        return new EconomySettings(start, max, minPay, cooldown, symbol,
                y.getBoolean("currency.compact-format", true), cache, page, hist,
                y.getBoolean("kick-if-account-unavailable", true));
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Reads whole-unit money from YAML and returns hundredths. */
    private static long money(YamlConfiguration y, String file, String path, String def, long minCents, ValidationReport r) {
        String raw = String.valueOf(y.get(path, def));
        try {
            BigDecimal units = new BigDecimal(raw.trim());
            if (units.signum() < 0 || units.compareTo(BigDecimal.valueOf(Money.MAX_PARSED / Money.SCALE)) > 0) {
                throw new NumberFormatException("out of range");
            }
            long cents = Money.fromUnits(units);
            if (cents < minCents) {
                throw new NumberFormatException("too small");
            }
            return cents;
        } catch (NumberFormatException | ArithmeticException e) {
            r.error(file, path, "invalid amount '" + raw + "' - using default " + def);
            return Money.fromUnits(new BigDecimal(def));
        }
    }
}
