# CentricXMC Ultimate

An original, configuration-driven survival plugin for **Paper 26.3 (Java 25)**, built for the CentricXMC server.

> **Development status: stage 1 of the roadmap. Source is complete for the modules listed below, but the
> plugin has NOT yet been compiled against Paper or run on a server.** See [docs/STATUS.md](docs/STATUS.md)
> for exactly what is implemented, what was tested, and what was not.

## Included in stage 1
- Economy: balances, `/pay`, `/baltop`, `/money` (admin give/take/set/stats/history), ledger with duplicate protection
- SQLite (default) or MySQL storage, async access, versioned migrations, automatic pre-migration backup (SQLite)
- Shop: main menu, category menus with pages, quantity + confirmation menu, buy and sell, per-item permissions
- Dedicated **Redstone** category (31 configurable entries) using the same menus as every other category
- Spawn: `/spawn`, `/setspawn`, spawn world loading and protection
- Admin: `/shopedit`, `/centricxmc reload|status|debug`, audit log
- Config files with defaults, comments and validation; safe reload

## Roadmap (not implemented yet)
Keys, kits, auction house, orders, worth/sell commands, custom spawners, homes/spawn/RTP/TPA, teams,
messaging/ignore, statistics, scoreboard/tablist, Vault and PlaceholderAPI hooks, remaining config files.

There is no AFK system and none is planned.

See [INSTALLATION.md](INSTALLATION.md), [BUILD.md](BUILD.md), [COMMANDS.md](COMMANDS.md),
[PERMISSIONS.md](PERMISSIONS.md), [CONFIGURATION.md](CONFIGURATION.md), [CHANGELOG.md](CHANGELOG.md).

Bedrock players (Geyser/Floodgate) are supported by design: menus are plain chest inventories and
names with the Floodgate prefix are accepted. This is untested.
