package com.centricxmc.ultimate;

import com.centricxmc.ultimate.command.AdminCommand;
import com.centricxmc.ultimate.command.BalTopCommand;
import com.centricxmc.ultimate.command.BalanceCommand;
import com.centricxmc.ultimate.command.MoneyAliasCommand;
import com.centricxmc.ultimate.command.MoneyCommand;
import com.centricxmc.ultimate.command.SellCommand;
import com.centricxmc.ultimate.command.SellHistoryCommand;
import com.centricxmc.ultimate.command.SellProgressCommand;
import com.centricxmc.ultimate.command.TopSellCommand;
import com.centricxmc.ultimate.command.WorthCommand;
import com.centricxmc.ultimate.command.PayCommand;
import com.centricxmc.ultimate.command.ShopCommand;
import com.centricxmc.ultimate.command.ShopEditCommand;
import com.centricxmc.ultimate.config.ConfigException;
import com.centricxmc.ultimate.config.ConfigManager;
import com.centricxmc.ultimate.config.SettingsLoader;
import com.centricxmc.ultimate.config.ValidationReport;
import com.centricxmc.ultimate.database.AuditLog;
import com.centricxmc.ultimate.database.Database;
import com.centricxmc.ultimate.database.Migrations;
import com.centricxmc.ultimate.economy.EconomyService;
import com.centricxmc.ultimate.economy.EconomySettings;
import com.centricxmc.ultimate.listener.AccountListener;
import com.centricxmc.ultimate.menu.Menu;
import com.centricxmc.ultimate.menu.MenuListener;
import com.centricxmc.ultimate.menu.MenuStyle;
import com.centricxmc.ultimate.shop.ShopCategory;
import com.centricxmc.ultimate.shop.ShopManager;
import com.centricxmc.ultimate.shop.ShopService;
import com.centricxmc.ultimate.spawn.SpawnListener;
import com.centricxmc.ultimate.spawn.SpawnManager;
import com.centricxmc.ultimate.spawn.SpawnSettings;
import com.centricxmc.ultimate.worth.ProgressCache;
import com.centricxmc.ultimate.worth.SellRepository;
import com.centricxmc.ultimate.worth.SellService;
import com.centricxmc.ultimate.worth.WorthListener;
import com.centricxmc.ultimate.worth.WorthLoader;
import com.centricxmc.ultimate.worth.WorthManager;
import com.centricxmc.ultimate.worth.menu.SellMenu;
import com.centricxmc.ultimate.worth.menu.SellMenuListener;
import com.centricxmc.ultimate.command.SpawnCommand;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** CentricXMC Ultimate - plugin entry point. Module wiring only; logic lives in the modules. */
public final class CentricXMCPlugin extends JavaPlugin {
    private ConfigManager configs;
    private final Messages messages = new Messages();
    private final SoundService sounds = new SoundService();
    private MenuStyle style;
    private Database database;
    private AuditLog audit;
    private EconomyService economy;
    private final ShopManager shopManager = new ShopManager();
    private ShopService shopService;
    private PayCommand payCommand;
    private SpawnManager spawn;
    private final WorthManager worth = new WorthManager();
    private final ProgressCache progress = new ProgressCache();
    private SellRepository sellRepository;
    private SellService sellService;
    private BukkitTask sweepTask;

    @Override
    public void onEnable() {
        spawn = new SpawnManager(getLogger()); // created here: the plugin logger is not ready in field initializers
        configs = new ConfigManager(this);
        style = new MenuStyle(configs);
        ValidationReport report = new ValidationReport();
        try {
            Map<String, YamlConfiguration> fresh = configs.loadFresh();
            var dbSettings = SettingsLoader.database(fresh.get("database.yml"), getDataFolder().toPath(), report);
            var ecoSettings = SettingsLoader.economy(fresh.get("economy.yml"), report);
            var shop = ShopManager.parse(fresh.get("shop.yml"), fresh.get("menus.yml"), report);
            var worthTable = WorthLoader.parseWorth(fresh.get("worth.yml"), report);
            var sellSettings = WorthLoader.parseSell(fresh.get("sell.yml"), worthTable, report);
            shop = WorthLoader.alignShop(shop, worthTable, sellSettings.shopSync(), report);
            if (report.hasErrors() && (report.errors().stream().anyMatch(e -> e.startsWith("database.yml")
                    || e.startsWith("economy.yml")))) {
                report.errors().forEach(e -> getLogger().severe(e));
                throw new ConfigException("Invalid database.yml/economy.yml - fix the errors above and restart.");
            }
            report.errors().forEach(e -> getLogger().warning(e));
            report.warnings().forEach(w -> getLogger().warning(w));
            configs.use(fresh);
            messages.load(fresh.get("messages.yml"));
            sounds.load(fresh.get("sounds.yml"));
            shopManager.apply(shop);
            worth.apply(worthTable, sellSettings);

            getDataFolder().mkdirs();
            database = Database.open(dbSettings, Migrations.all(), getLogger());
            getLogger().info("Database ready: " + dbSettings.describe() + ", schema v" + database.schemaVersion());
            audit = new AuditLog(database, getLogger());
            economy = new EconomyService(database, ecoSettings, getLogger());
            sellRepository = new SellRepository(database);
        } catch (Exception e) {
            getLogger().severe("CentricXMC could not start: " + e.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        shopService = new ShopService(this);
        sellService = new SellService(this);
        BalanceCommand balance = new BalanceCommand(this);
        payCommand = new PayCommand(this);
        register("balance", balance, balance);
        register("pay", payCommand, payCommand);
        register("baltop", new BalTopCommand(this), null);
        MoneyCommand money = new MoneyCommand(this, balance);
        register("money", money, money);
        MoneyAliasCommand moneyAlias = new MoneyAliasCommand(this, money);
        register("addmoney", moneyAlias, moneyAlias);
        register("removemoney", moneyAlias, moneyAlias);
        register("setmoney", moneyAlias, moneyAlias);
        WorthCommand worthCmd = new WorthCommand(this);
        register("worth", worthCmd, worthCmd);
        SellCommand sellCmd = new SellCommand(this);
        register("sell", sellCmd, sellCmd);
        register("sellhand", sellCmd, sellCmd);
        register("sellall", sellCmd, sellCmd);
        SellHistoryCommand historyCmd = new SellHistoryCommand(this);
        register("sellhistory", historyCmd, historyCmd);
        SellProgressCommand progressCmd = new SellProgressCommand(this);
        register("sellmulti", progressCmd, progressCmd);
        register("sellprogress", progressCmd, progressCmd);
        TopSellCommand topSell = new TopSellCommand(this);
        register("topsell", topSell, topSell);
        ShopCommand shopCmd = new ShopCommand(this);
        register("shop", shopCmd, shopCmd);
        ShopEditCommand edit = new ShopEditCommand(this);
        register("shopedit", edit, edit);
        SpawnCommand spawnCmd = new SpawnCommand(this);
        register("spawn", spawnCmd, null);
        register("setspawn", spawnCmd, null);
        AdminCommand admin = new AdminCommand(this);
        register("centricxmc", admin, admin);

        // Spawn (non-fatal: a bad spawn.yml only disables the spawn feature)
        ValidationReport spawnReport = new ValidationReport();
        SpawnSettings spawnSettings = SpawnManager.parse(configs.get("spawn.yml"), spawnReport);
        spawnReport.errors().forEach(e -> getLogger().warning(e));
        spawn.apply(spawnSettings);
        Bukkit.getPluginManager().registerEvents(new SpawnListener(this), this);
        Bukkit.getPluginManager().registerEvents(new AccountListener(this), this);
        Bukkit.getPluginManager().registerEvents(new WorthListener(this), this);
        Bukkit.getPluginManager().registerEvents(new SellMenuListener(), this);
        Bukkit.getPluginManager().registerEvents(new MenuListener(
                () -> configs.get("config.yml").getInt("menus.click-cooldown-ms", 150)), this);

        long sweepTicks = Math.max(30, configs.get("config.yml").getLong("shop.cache-sweep-seconds", 300)) * 20L;
        sweepTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            Set<UUID> online = Bukkit.getOnlinePlayers().stream().map(Player::getUniqueId).collect(Collectors.toSet());
            int removed = economy.sweep(online);
            progress.sweep(online);
            if (removed > 0 && configs.get("config.yml").getBoolean("debug", false)) {
                getLogger().info("Released " + removed + " cached account(s) of offline players.");
            }
        }, sweepTicks, sweepTicks);

        // Players already online (e.g. after /reload): make sure their accounts are cached.
        for (Player p : Bukkit.getOnlinePlayers()) {
            economy.loadAccount(p.getUniqueId(), p.getName());
            loadProgress(p.getUniqueId());
        }
        getLogger().info("CentricXMC " + getPluginMeta().getVersion() + " enabled: " + shopManager.categoryCount()
                + " shop categories, " + shopManager.itemCount() + " shop items, " + worth.table().size()
                + " sellable items in " + worth.table().categories().size() + " worth categories.");
    }

    @Override
    public void onDisable() {
        if (sweepTask != null) {
            sweepTask.cancel();
        }
        if (shopService != null) {
            shopService.shutdown();
        }
        if (sellService != null) {
            sellService.shutdown(); // before closing menus: items in the sell menu are handed back, not sold
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            var top = p.getOpenInventory().getTopInventory().getHolder(false);
            if (top instanceof Menu || top instanceof SellMenu) {
                p.closeInventory();
            }
        }
        if (database != null) {
            database.close(); // drains queued writes, then closes the connection
        }
        getLogger().info("CentricXMC disabled.");
    }

    private void register(String name, org.bukkit.command.CommandExecutor executor, org.bukkit.command.TabCompleter tab) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().severe("Command '" + name + "' is missing from plugin.yml");
            return;
        }
        cmd.setExecutor(executor);
        if (tab != null) {
            cmd.setTabCompleter(tab);
        }
    }

    /** Re-reads every config. Nothing is applied unless all files load and validate. Database settings need a restart. */
    public ValidationReport reloadAll() throws ConfigException {
        Map<String, YamlConfiguration> fresh = configs.loadFresh();
        ValidationReport report = new ValidationReport();
        EconomySettings eco = SettingsLoader.economy(fresh.get("economy.yml"), report);
        SettingsLoader.database(fresh.get("database.yml"), getDataFolder().toPath(), report);
        var shop = ShopManager.parse(fresh.get("shop.yml"), fresh.get("menus.yml"), report);
        var worthTable = WorthLoader.parseWorth(fresh.get("worth.yml"), report);
        var sellSettings = WorthLoader.parseSell(fresh.get("sell.yml"), worthTable, report);
        shop = WorthLoader.alignShop(shop, worthTable, sellSettings.shopSync(), report);
        if (!report.errors().isEmpty()) {
            report.errors().forEach(e -> getLogger().warning(e));
            throw new ConfigException(report.errors().size() + " configuration error(s): " + report.errors().get(0));
        }
        configs.use(fresh);
        messages.load(fresh.get("messages.yml"));
        sounds.load(fresh.get("sounds.yml"));
        economy.updateSettings(eco);
        shopManager.apply(shop);
        worth.apply(worthTable, sellSettings);
        ValidationReport spawnReport = new ValidationReport();
        spawn.apply(SpawnManager.parse(fresh.get("spawn.yml"), spawnReport));
        spawnReport.errors().forEach(e -> report.warn("spawn.yml", "-", e));
        return report;
    }

    /** Loads a player's sell progress into the cache (async). Safe to call more than once. */
    public void loadProgress(UUID id) {
        if (sellRepository == null) {
            return;
        }
        sellRepository.stats(id).whenComplete((stats, error) -> {
            if (error != null) {
                getLogger().warning("Could not load sell progress for " + id + ": " + error.getMessage());
            } else {
                progress.put(id, stats);
            }
        });
    }

    /** Runs on the main thread (from any thread). Silently ignored if the plugin is already disabled. */
    public void sync(Runnable task) {
        if (isEnabled()) {
            Bukkit.getScheduler().runTask(this, task);
        }
    }

    /** Like {@link #sync} but logs {@code context} at SEVERE if the plugin is gone (so an admin can repair it). */
    public void syncOrLog(Runnable task, String context) {
        if (isEnabled()) {
            Bukkit.getScheduler().runTask(this, task);
        } else {
            getLogger().severe("Plugin disabled before an operation finished; manual check needed: " + context);
        }
    }

    public ConfigManager configs() { return configs; }
    public Messages messages() { return messages; }
    public SoundService sounds() { return sounds; }
    public MenuStyle style() { return style; }
    public Database database() { return database; }
    public AuditLog audit() { return audit; }
    public EconomyService economy() { return economy; }
    public ShopManager shopManager() { return shopManager; }
    public ShopService shopService() { return shopService; }
    public PayCommand payCommand() { return payCommand; }
    public SpawnManager spawn() { return spawn; }
    public WorthManager worth() { return worth; }
    public ProgressCache progress() { return progress; }
    public SellRepository sellRepository() { return sellRepository; }
    public SellService sellService() { return sellService; }
}
