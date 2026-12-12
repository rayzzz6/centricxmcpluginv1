package com.centricxmc.ultimate.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Money is stored as a {@code long} number of hundredths ("cents") to avoid floating point errors.
 * Input accepts plain numbers and k / m / b / t suffixes (e.g. 2.5k, 1m).
 */
public final class Money {
    public static final long SCALE = 100L;
    /** Hard upper bound for any single parsed amount (1 quadrillion whole units). */
    public static final long MAX_PARSED = 1_000_000_000_000_000L * SCALE;

    private static final Pattern INPUT = Pattern.compile("^(\\d+(?:\\.\\d+)?)([kmbt]?)$");

    private Money() {}

    /** Parses user input. Extra decimals beyond 2 are truncated. Empty if invalid or too large. */
    public static OptionalLong parse(String raw) {
        if (raw == null) {
            return OptionalLong.empty();
        }
        String s = raw.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("_", "");
        if (s.startsWith("$")) {
            s = s.substring(1);
        }
        var m = INPUT.matcher(s);
        if (!m.matches() || m.group(1).length() > 30) {
            return OptionalLong.empty();
        }
        BigDecimal value = new BigDecimal(m.group(1)).multiply(multiplier(m.group(2)));
        BigDecimal cents = value.multiply(BigDecimal.valueOf(SCALE)).setScale(0, RoundingMode.DOWN);
        if (cents.compareTo(BigDecimal.valueOf(MAX_PARSED)) > 0) {
            return OptionalLong.empty();
        }
        return OptionalLong.of(cents.longValueExact());
    }

    /** Converts a config number (whole units, up to 2 decimals) to hundredths. */
    public static long fromUnits(BigDecimal units) {
        return units.multiply(BigDecimal.valueOf(SCALE)).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static BigDecimal multiplier(String suffix) {
        return switch (suffix) {
            case "k" -> BigDecimal.valueOf(1_000L);
            case "m" -> BigDecimal.valueOf(1_000_000L);
            case "b" -> BigDecimal.valueOf(1_000_000_000L);
            case "t" -> BigDecimal.valueOf(1_000_000_000_000L);
            default -> BigDecimal.ONE;
        };
    }

    /** "$1,234.50" (decimals dropped for whole amounts). */
    public static String formatFull(long cents, String symbol) {
        DecimalFormat df = new DecimalFormat(cents % SCALE == 0 ? "#,##0" : "#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
        return sign(cents) + symbol + df.format(BigDecimal.valueOf(Math.abs(cents)).movePointLeft(2));
    }

    /** "$1.25K", "$3.4M" ... */
    public static String formatCompact(long cents, String symbol) {
        BigDecimal units = BigDecimal.valueOf(Math.abs(cents)).movePointLeft(2);
        String[] suffix = {"", "K", "M", "B", "T", "Q"};
        int idx = 0;
        BigDecimal thousand = BigDecimal.valueOf(1000);
        while (units.compareTo(thousand) >= 0 && idx < suffix.length - 1) {
            units = units.divide(thousand, 6, RoundingMode.DOWN);
            idx++;
        }
        DecimalFormat df = new DecimalFormat(idx == 0 && cents % SCALE == 0 ? "#,##0" : "#,##0.##", DecimalFormatSymbols.getInstance(Locale.US));
        df.setRoundingMode(RoundingMode.DOWN);
        return sign(cents) + symbol + df.format(units) + suffix[idx];
    }

    private static String sign(long cents) {
        return cents < 0 ? "-" : "";
    }
}
