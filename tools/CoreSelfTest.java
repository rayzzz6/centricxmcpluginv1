import com.centricxmc.ultimate.database.*;
import com.centricxmc.ultimate.economy.*;
import com.centricxmc.ultimate.worth.*;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

/** Stand-alone checks for the Bukkit-free core (database, migrations, economy). Run via tools/run-core-tests.sh. */
public class CoreSelfTest {
    static int passed = 0, failed = 0;
    static void check(String name, boolean ok) {
        if (ok) { passed++; System.out.println("PASS  " + name); }
        else { failed++; System.out.println("FAIL  " + name); }
    }

    static DatabaseSettings settings(Path dir) {
        return new DatabaseSettings(Dialect.SQLITE, dir.resolve("test.db"), "", 0, "", "", "", Map.of(),
                "cxmc_", true, dir.resolve("backups"));
    }
    static EconomySettings eco(long start) {
        return new EconomySettings(start, 1_000_000_000_00L, 1_00L, 0, "$", false, 30, 10, 10, true);
    }

    public static void main(String[] args) throws Exception {
        Logger log = Logger.getLogger("test");
        Path dir = Files.createTempDirectory("cxmc-test");

        // ---- Money
        check("parse 1.5k", Money.parse("1.5k").orElse(-1) == 150_000L);
        check("parse $2,000", Money.parse("$2,000").orElse(-1) == 200_000L);
        check("parse 1m", Money.parse("1m").orElse(-1) == 100_000_000L);
        check("parse truncates 3rd decimal", Money.parse("0.019").orElse(-1) == 1L);
        check("reject negative", Money.parse("-5").isEmpty());
        check("reject exponent", Money.parse("1e9").isEmpty());
        check("reject NaN/words", Money.parse("NaN").isEmpty() && Money.parse("abc").isEmpty());
        check("reject huge", Money.parse("99999999999999999t").isEmpty());
        check("format full", Money.formatFull(123450L, "$").equals("$1,234.50"));
        check("format whole", Money.formatFull(500000L, "$").equals("$5,000"));
        check("format compact", Money.formatCompact(125_000_00L, "$").equals("$125K")
                && Money.formatCompact(3_400_000_00L, "$").equals("$3.4M"));

        // ---- Migrations + schema
        Database db = Database.open(settings(dir), Migrations.all(), log);
        check("migrations applied (v3)", db.schemaVersion() == 3);
        EconomyService econ = new EconomyService(db, eco(100_00L), log);

        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        check("create account with starting balance", econ.loadAccount(a, "Alice").join() == 100_00L);
        econ.loadAccount(b, "Bob").join();
        check("cached balance", econ.cachedBalance(a).orElse(-1L) == 100_00L);

        // ---- Deposit / withdraw / insufficient
        check("deposit", econ.deposit(a, 50_00L, TxType.ADMIN_GIVE, "t").join().success());
        check("balance after deposit", econ.balanceOf(a).join().orElse(-1L) == 150_00L);
        check("withdraw", econ.withdraw(a, 25_00L, TxType.ADMIN_TAKE, "t").join().success());
        check("insufficient funds", econ.withdraw(a, 1_000_00L, TxType.ADMIN_TAKE, "t").join().status() == TxResult.Status.INSUFFICIENT_FUNDS);
        check("balance unchanged after failure", econ.balanceOf(a).join().orElse(-1L) == 125_00L);
        check("invalid amount 0", econ.deposit(a, 0, TxType.ADMIN_GIVE, "t").join().status() == TxResult.Status.INVALID_AMOUNT);
        check("invalid amount negative", econ.deposit(a, -5, TxType.ADMIN_GIVE, "t").join().status() == TxResult.Status.INVALID_AMOUNT);
        check("unknown account", econ.deposit(UUID.randomUUID(), 5, TxType.ADMIN_GIVE, "t").join().status() == TxResult.Status.ACCOUNT_NOT_FOUND);

        // ---- Duplicate prevention
        String ref = "dup-test-1";
        check("first use of ref ok", econ.deposit(a, 10_00L, TxType.ADMIN_GIVE, "t", ref).join().success());
        check("second use of ref rejected", econ.deposit(a, 10_00L, TxType.ADMIN_GIVE, "t", ref).join().status() == TxResult.Status.DUPLICATE);
        check("duplicate did not change balance", econ.balanceOf(a).join().orElse(-1L) == 135_00L);

        // ---- Transfer is atomic and conserves money
        TxResult tr = econ.transfer(a, b, 35_00L, TxType.PAY, "pay").join();
        check("transfer ok", tr.success() && tr.fromBalanceAfter() == 100_00L && tr.toBalanceAfter() == 135_00L);
        check("failed transfer moves nothing", econ.transfer(a, b, 999_999_00L, TxType.PAY, "pay").join().status() == TxResult.Status.INSUFFICIENT_FUNDS
                && econ.balanceOf(a).join().get() == 100_00L && econ.balanceOf(b).join().get() == 135_00L);
        check("transfer to missing account moves nothing", econ.transfer(a, UUID.randomUUID(), 1_00L, TxType.PAY, "pay").join().status() == TxResult.Status.ACCOUNT_NOT_FOUND
                && econ.balanceOf(a).join().get() == 100_00L);

        // ---- Balance cap
        check("balance limit enforced", econ.deposit(a, 1_000_000_000_00L, TxType.ADMIN_GIVE, "t").join().status() == TxResult.Status.BALANCE_LIMIT);

        // ---- Concurrency: 200 parallel withdrawals of 1.00 from 100.00 must succeed exactly 100 times
        List<CompletableFuture<TxResult>> fs = new ArrayList<>();
        for (int i = 0; i < 200; i++) fs.add(econ.withdraw(a, 1_00L, TxType.SHOP_BUY, "race"));
        long ok = fs.stream().map(CompletableFuture::join).filter(TxResult::success).count();
        check("concurrent withdrawals never overdraw (100 of 200 succeed)", ok == 100 && econ.balanceOf(a).join().get() == 0L);

        // ---- set balance, history, top, stats, find
        check("set balance", econ.setBalance(a, 777_00L, "admin").join().success() && econ.balanceOf(a).join().get() == 777_00L);
        check("set balance above cap rejected", econ.setBalance(a, 2_000_000_000_00L, "x").join().status() == TxResult.Status.BALANCE_LIMIT);
        List<TxRecord> hist = econ.history(a, 0, 5).join();
        check("history returns newest first", !hist.isEmpty() && hist.get(0).type().equals("ADMIN_SET"));
        List<AccountInfo> top = econ.top(0, 10).join();
        check("baltop ordered", top.size() == 2 && top.get(0).name().equals("Alice") && top.get(0).balance() >= top.get(1).balance());
        EconomyStats st = econ.stats().join();
        check("stats", st.accounts() == 2 && st.totalMoneyCents().longValue() == 777_00L + 135_00L && st.transactions() > 5);
        check("find by name case-insensitive", econ.findByName("bOb").join().map(AccountInfo::uuid).orElse(null).equals(b));
        check("find unknown name", econ.findByName("Nobody").join().isEmpty());

        // ---- SQL injection attempt via name
        UUID c3 = UUID.randomUUID();
        econ.loadAccount(c3, "x'); DROP TABLE cxmc_accounts;--").join();
        check("injection-looking name is stored as data", econ.stats().join().accounts() == 3);

        // ---- Reconnect: rejoin keeps balance, no second starting grant
        econ.unload(a);
        check("rejoin keeps balance", econ.loadAccount(a, "Alice").join() == 777_00L);
        long startingEntries = econ.history(a, 0, 1000).join().stream().filter(r -> r.type().equals("STARTING")).count();
        check("only one starting-balance entry", startingEntries == 1);
        check("sweep removes offline cache", econ.sweep(Set.of()) >= 2 && econ.cachedAccounts() == 0);

        // ---- Persistence across restart
        db.close();
        Database db2 = Database.open(settings(dir), Migrations.all(), log);
        EconomyService econ2 = new EconomyService(db2, eco(100_00L), log);
        check("data survives restart", econ2.balanceOf(a).join().orElse(-1L) == 777_00L && econ2.balanceOf(b).join().orElse(-1L) == 135_00L);
        check("no migrations re-applied", db2.schemaVersion() == 3);
        check("duplicate ref still rejected after restart", econ2.deposit(a, 1, TxType.ADMIN_GIVE, "t", ref).join().status() == TxResult.Status.DUPLICATE);

        // ---- Migration upgrade path: pretend an older plugin (only v1) created the DB, then upgrade
        Path dir2 = Files.createTempDirectory("cxmc-test2");
        Database old = Database.open(settings(dir2), Migrations.all().subList(0, 1), log);
        EconomyService oe = new EconomyService(old, eco(50_00L), log);
        UUID u = UUID.randomUUID();
        oe.loadAccount(u, "Old").join();
        old.close();
        Database up = Database.open(settings(dir2), Migrations.all(), log);
        check("upgrade v1 -> v2 keeps data", new EconomyService(up, eco(50_00L), log).balanceOf(u).join().orElse(-1L) == 50_00L && up.schemaVersion() == 2);
        boolean backup = Files.exists(dir2.resolve("backups")) && Files.list(dir2.resolve("backups")).findAny().isPresent();
        check("pre-migration backup created", backup);
        up.close();

        // ---- Refuse a database from a NEWER plugin
        Path dir3 = Files.createTempDirectory("cxmc-test3");
        List<Migration> extra = new ArrayList<>(Migrations.all());
        extra.add(new Migration(3, "future", ctx -> ctx.exec("CREATE TABLE cxmc_future (x INT)")));
        Database fut = Database.open(settings(dir3), extra, log);
        fut.close();
        boolean refused = false;
        try { Database.open(settings(dir3), Migrations.all(), log).close(); }
        catch (SQLException e) { refused = e.getMessage().contains("newer"); }
        check("refuses newer database (no downgrade damage)", refused);

        // ---- Failed migration rolls back
        Path dir4 = Files.createTempDirectory("cxmc-test4");
        List<Migration> bad = new ArrayList<>(Migrations.all());
        bad.add(new Migration(3, "broken", ctx -> { ctx.exec("CREATE TABLE cxmc_half (x INT)"); ctx.exec("THIS IS NOT SQL"); }));
        boolean failedCleanly = false;
        try { Database.open(settings(dir4), bad, log).close(); } catch (SQLException e) { failedCleanly = true; }
        Database again = Database.open(settings(dir4), Migrations.all(), log);
        boolean noHalf = again.submit(c -> { try (var rs = c.getMetaData().getTables(null, null, "cxmc_half", null)) { return !rs.next(); } }).join();
        check("failed migration is rolled back", failedCleanly && noHalf && again.schemaVersion() == 2);
        again.close();

        // ---- Worth: multipliers
        var ranks = List.of(new Multipliers.Rank("vip", "p.vip", 1100), new Multipliers.Rank("mvp", "p.mvp", 1200));
        var tiers = List.of(new Multipliers.Tier(10_000L, 50), new Multipliers.Tier(100L, 20));
        Multipliers mu = new Multipliers(1000, 1300, ranks, true, tiers, Map.of());
        check("multiplier default", mu.rankMilli(p -> false) == 1000);
        check("multiplier highest rank wins", mu.rankMilli(p -> true) == 1200 && "mvp".equals(mu.rankId(p -> true)));
        check("progress bonus tiers (unsorted input)", mu.bonusMilli("x", 99) == 0 && mu.bonusMilli("x", 100) == 20 && mu.bonusMilli("x", 10_000) == 50);
        check("effective = rank + bonus", mu.effectiveMilli(p -> true, "x", 10_000) == 1250);
        check("effective capped at max", new Multipliers(1000, 1100, ranks, true, tiers, Map.of()).effectiveMilli(p -> true, "x", 10_000) == 1100);
        check("next tier", mu.nextTier("x", 100).get().earnedCents() == 10_000L && mu.nextTier("x", 10_000).isEmpty());
        check("payout rounds down", Multipliers.payout(150, 3, 1250) == 562L && Multipliers.payout(100, 64, 1000) == 6400L);
        boolean overflow = false;
        try { Multipliers.payout(Long.MAX_VALUE, 1000, 5000); } catch (ArithmeticException e) { overflow = true; }
        check("payout overflow detected", overflow);
        check("multiplier format", Multipliers.format(1250).equals("1.25") && Multipliers.format(1000).equals("1.00") && Multipliers.format(1105).equals("1.105"));
        var wt = new WorthTable(List.of(new WorthTable.Category("c", "C", "STONE")), Map.of("STONE", new WorthTable.Entry("STONE", "c", 50)));
        check("worth lookup case-insensitive", wt.get("stone").cents() == 50 && wt.get("DIRT") == null && wt.size() == 1);

        // ---- Worth: atomic payout + history
        Database wdb = Database.open(settings(Files.createTempDirectory("cxmc-test6")), Migrations.all(), log);
        EconomyService weco = new EconomyService(wdb, eco(0L), log);
        SellRepository repo = new SellRepository(wdb);
        UUID w = UUID.randomUUID();
        weco.loadAccount(w, "Wendy").join();
        var lines = List.of(new SellRepository.SellLine("WHEAT", "crops", 10, 150, 1200, 1800),
                new SellRepository.SellLine("COAL", "ores", 5, 200, 1000, 1000));
        var tx = new TxType("SELL");
        var r1 = weco.deposit(w, 2800, tx, "sell", "sell:1", c -> { repo.record(c, w, "Wendy", "sell:1", lines, "ALL", 1L); return null; }).join();
        check("sell payout succeeds", r1.success() && weco.balanceOf(w).join().get() == 2800L);
        check("history stored", repo.history(w, 0, 10).join().size() == 2 && repo.historyCount(w).join() == 2L);
        var wst = repo.stats(w).join();
        check("stats stored per category", wst.get("crops").earnedCents() == 1800 && wst.get("ores").items() == 5);
        var dup = weco.deposit(w, 2800, tx, "sell", "sell:1", c -> { repo.record(c, w, "Wendy", "sell:1", lines, "ALL", 2L); return null; }).join();
        check("duplicate ref pays nothing and writes no history", dup.status() == TxResult.Status.DUPLICATE
                && weco.balanceOf(w).join().get() == 2800L && repo.historyCount(w).join() == 2L);
        var wbad = weco.deposit(w, 100, tx, "sell", "sell:2", c -> { throw new SQLException("boom"); }).join();
        check("failing history rolls back the payout", wbad.status() == TxResult.Status.DATABASE_ERROR
                && weco.balanceOf(w).join().get() == 2800L);
        wdb.submit(c -> { repo.record(c, w, "Wendy", "sell:3", List.of(lines.get(0)), "HAND", 3L); return null; }).join();
        check("stats accumulate (update path)", repo.stats(w).join().get("crops").earnedCents() == 3600L);
        check("top sellers", repo.topSellers(5).join().get(0).name().equals("Wendy") && repo.topSellers(5).join().get(0).earnedCents() == 4600L);
        check("top materials", repo.topMaterials(5).join().get(0).material().equals("WHEAT"));
        check("totals", repo.totals().join().sales() == 2L);
        wdb.close();

        // ---- Status helpers
        Database s = Database.open(settings(Files.createTempDirectory("cxmc-test5")), Migrations.all(), log);
        check("ping works / available", s.ping().join() >= 0 && s.isAvailable());
        s.close();
        boolean rejected = false;
        try { s.submit(c -> 1).join(); } catch (Exception e) { rejected = true; }
        check("operations after close fail cleanly", rejected);

        System.out.println("\n" + passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
