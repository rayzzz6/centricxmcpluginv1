# Changelog

## 0.2.0-dev (Phase 2: worth & selling, unreleased)
- New: `/worth /sell /sellhand /sellall /sellhistory /sellmulti /sellprogress /topsell`, `/addmoney /removemoney /setmoney`
- New configs: `worth.yml` (220 original default prices, 9 categories), `sell.yml` (mode, multipliers, progress, shop-sync); sell menus in `menus.yml`
- Migration 3: `sell_history`, `sell_stats` (older migrations untouched)
- EconomyService: deposit overload that runs extra SQL in the same transaction (payout + history are atomic)

## 0.1.0-dev (stage 1, unreleased)
- Project, Gradle build, plugin.yml
- Database layer with migrations (v1 economy, v2 audit log), SQLite/MySQL
- Economy service, ledger, `/balance /pay /baltop /money`
- Shop framework, category menus, quantity/confirm menus, Redstone category, `/shop`, `/shopedit`
- Config validation, `/centricxmc reload|status|debug`
- Spawn module: `/spawn`, `/setspawn`, spawn world loading, first-join/respawn teleport, spawn protection, `spawn.yml`
- GitHub Actions workflow to build the jar
