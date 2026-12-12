package com.centricxmc.ultimate.worth;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Sell multiplier rules. No Bukkit types: permissions are checked through a {@link Predicate}.
 *
 * <p>Multipliers are stored in thousandths ("milli"): 1.25x = 1250.
 * <br>effective = min(max, rankMultiplier + progressBonus)
 * <ul>
 *   <li>rankMultiplier: the HIGHEST multiplier among the ranks whose permission the player has
 *       (never lower than the default multiplier). Ranks do not stack with each other.</li>
 *   <li>progressBonus: bonus (additive) for the highest progress tier reached in that category, based on the
 *       money the player has earned from selling items of that category.</li>
 * </ul>
 */
public final class Multipliers {
    public record Rank(String id, String permission, int milli) {}

    /** {@code earnedCents} = lifetime money earned in the category to unlock {@code bonusMilli}. */
    public record Tier(long earnedCents, int bonusMilli) {}

    private final int defaultMilli;
    private final int maxMilli;
    private final List<Rank> ranks;
    private final boolean progressEnabled;
    private final List<Tier> defaultTiers;
    private final Map<String, List<Tier>> categoryTiers;

    public Multipliers(int defaultMilli, int maxMilli, List<Rank> ranks, boolean progressEnabled,
                       List<Tier> defaultTiers, Map<String, List<Tier>> categoryTiers) {
        this.defaultMilli = defaultMilli;
        this.maxMilli = Math.max(maxMilli, defaultMilli);
        this.ranks = List.copyOf(ranks);
        this.progressEnabled = progressEnabled;
        this.defaultTiers = sorted(defaultTiers);
        Map<String, List<Tier>> copy = new java.util.HashMap<>();
        categoryTiers.forEach((k, v) -> copy.put(k.toLowerCase(Locale.ROOT), sorted(v)));
        this.categoryTiers = Map.copyOf(copy);
    }

    public static Multipliers none() {
        return new Multipliers(1000, 1000, List.of(), false, List.of(), Map.of());
    }

    private static List<Tier> sorted(List<Tier> in) {
        List<Tier> out = new ArrayList<>(in);
        out.sort(Comparator.comparingLong(Tier::earnedCents));
        return List.copyOf(out);
    }

    public int defaultMilli() {
        return defaultMilli;
    }

    public int maxMilli() {
        return maxMilli;
    }

    public List<Rank> ranks() {
        return ranks;
    }

    public boolean progressEnabled() {
        return progressEnabled;
    }

    /** Highest granted rank multiplier (or the default). */
    public int rankMilli(Predicate<String> hasPermission) {
        int best = defaultMilli;
        for (Rank r : ranks) {
            if (r.milli() > best && hasPermission.test(r.permission())) {
                best = r.milli();
            }
        }
        return best;
    }

    /** Name of the best granted rank, or {@code null} when only the default applies. */
    public String rankId(Predicate<String> hasPermission) {
        int best = defaultMilli;
        String id = null;
        for (Rank r : ranks) {
            if (r.milli() > best && hasPermission.test(r.permission())) {
                best = r.milli();
                id = r.id();
            }
        }
        return id;
    }

    public List<Tier> tiers(String category) {
        List<Tier> own = categoryTiers.get(category == null ? "" : category.toLowerCase(Locale.ROOT));
        return own != null ? own : defaultTiers;
    }

    public int bonusMilli(String category, long earnedCents) {
        if (!progressEnabled) {
            return 0;
        }
        int bonus = 0;
        for (Tier t : tiers(category)) {
            if (earnedCents >= t.earnedCents()) {
                bonus = t.bonusMilli();
            }
        }
        return bonus;
    }

    /** The next tier the player has not reached yet, if any. */
    public Optional<Tier> nextTier(String category, long earnedCents) {
        if (!progressEnabled) {
            return Optional.empty();
        }
        for (Tier t : tiers(category)) {
            if (earnedCents < t.earnedCents()) {
                return Optional.of(t);
            }
        }
        return Optional.empty();
    }

    public int effectiveMilli(Predicate<String> hasPermission, String category, long earnedCents) {
        long sum = (long) rankMilli(hasPermission) + bonusMilli(category, earnedCents);
        return (int) Math.min(sum, maxMilli);
    }

    /**
     * Payout for {@code amount} items at {@code unitCents} each with a multiplier in thousandths, rounded DOWN
     * to a whole hundredth. Computed with big integers so it can never silently overflow.
     *
     * @throws ArithmeticException if the result does not fit into a long
     */
    public static long payout(long unitCents, int amount, int multiplierMilli) {
        BigInteger v = BigInteger.valueOf(unitCents).multiply(BigInteger.valueOf(amount))
                .multiply(BigInteger.valueOf(multiplierMilli)).divide(BigInteger.valueOf(1000));
        return v.longValueExact();
    }

    /** "1.25" style text for chat/lore (always at least 2 decimals, trailing zeros trimmed to 2). */
    public static String format(int milli) {
        double v = milli / 1000.0;
        String s = String.format(Locale.ROOT, "%.3f", v);
        if (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }
}
