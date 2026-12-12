# Status (honest report)

## Implemented (source written)
Database + migrations, economy, shop framework (buy and sell), Redstone category, commands, config validation, reload, audit log.

## Tested
Run in the authoring sandbox (Java 21, SQLite) via `tools/CoreSelfTest.java`: 50 checks, all passing:
money parsing/formatting, migrations (fresh, upgrade, failed-migration rollback, newer-DB refusal, backup),
account creation, deposit/withdraw/transfer atomicity, duplicate-reference rejection, balance cap,
200-way concurrent withdrawals never overdraw, persistence across restart, history, baltop, stats.
Static checks (scripts): all YAML parses; every command/permission/message key/sound used in code exists;
all message placeholders are supplied; shop slots do not collide; all required Redstone entries present;
no reference-plugin branding and no AFK code or config anywhere in the project.

## NOT tested
- Compilation against the Paper API (none available in the sandbox). Expect some first-build errors.
- Anything that runs on a server: commands, menus, clicks, sounds, join/quit, reload, shop buying/selling, Redstone category in-game.
- Java 25 (sandbox had 21), Paper 26.3, MySQL, Geyser/Bedrock.
- Items to verify on first build: Paper API coordinates, `ItemFlag.HIDE_ADDITIONAL_TOOLTIP`, `Inventory#getHolder(boolean)`,
  `AsyncPlayerPreLoginEvent#disallow(Result, Component)`, `getPluginMeta()`.

## Known limitations
- All database work is serialized on one thread (safe, but MySQL is not parallel).
- If the server stops while a purchase/sale is mid-flight, a SEVERE log line with the details is written for manual repair.
- Vault/PlaceholderAPI not integrated yet.

## Spawn module (added after stage 1)
Implemented in source, NOT compiled or run. Unverified assumptions: a world folder in the server root loads with
`WorldCreator` on Paper 26.3 (if your server uses a different world folder layout it may not; the console will say so),
`Player#teleportAsync`, `PlayerRespawnEvent#isAnchorSpawn`. The Polonia map data itself was inspected offline
(level.dat, region files): spawn point chosen from the block data (open sky, solid andesite floor, flat plaza), not tested in-game.

## Not implemented
Keys, kits, auction house, orders, worth/sell commands, spawners, homes/spawn/RTP/TPA, teams, messaging, statistics,
scoreboard/tablist, remaining config files.


## Phase 2 - Worth & selling (added)
**Implemented (source written):** worth.yml/sell.yml loading + validation, /worth browser, /sell menu (confirm & close modes), /sellhand, /sellall (+confirmation), multipliers (rank permissions + per-category progress), history + stats tables (migration 3, written in the SAME transaction as the payout), /sellhistory, /sellmulti, /sellprogress, /topsell, /addmoney /removemoney /setmoney, shop-vs-worth consistency check (warn or use-worth).

**Tested (sandbox, Java 21):** whole Phase 2 core compiles with javac; multiplier/payout math checks pass (9/9 run). Static checks: YAML valid, commands registered = declared, permissions declared, sounds/menu keys exist, no reference branding or AFK.

**Written but NOT run here (no SQLite JDBC driver in sandbox):** new DB tests in tools/CoreSelfTest.java (atomic payout+history, duplicate ref, rollback, stats, top lists, schema v3). Run tools/run-core-tests.sh where a sqlite-jdbc jar exists.

**NOT compiled:** all Bukkit-dependent code (loader, SellService, menus, commands, wiring) - no Paper API in the sandbox. Expect first-build errors; send the build log.

**Not tested in game:** everything on a server. Check list: /sell menu both modes, closing returns items, /sellall confirm, multipliers via permission, history/progress menus, Bedrock (Geyser) use of the sell menu, /centricxmc reload with a bad worth.yml (must be refused).

**Known limitations:** items sitting in the /sell menu are lost on a server crash (they are returned on normal close/shutdown/quit); shop buy/sell does not use multipliers or history; no container (shulker) selling, no armor/tool/book/potion prices by default (add lines to worth.yml; only plain items sell); the reference's meta-item rotation and lore worth display are not built.
