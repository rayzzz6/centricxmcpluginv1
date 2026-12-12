# Commands

| Command | Aliases | Permission | Description |
|---|---|---|---|
| `/balance [player]` | `/bal` | `centricxmc.economy.balance` (+ `.others`) | Show a balance |
| `/pay <player> <amount>` | | `centricxmc.economy.pay` | Send money (accepts 1k, 2.5m ...) |
| `/baltop [page]` | `/balancetop` | `centricxmc.economy.baltop` | Richest players |
| `/money` | | `centricxmc.economy.balance` | Same as /balance |
| `/money history [player] [page]` | | `centricxmc.economy.history` (others: `economy.admin`) | Transaction history |
| `/money give\|take\|set <player> <amount>` | | `centricxmc.economy.admin` | Edit balances (audited) |
| `/money stats` | | `centricxmc.economy.admin` | Accounts, money in circulation |
| `/shop [category]` | | `centricxmc.shop.use` | Open the shop |
| `/shopedit <category> <item> <field> <value>` | | `centricxmc.shop.edit` | Fields: buy-price, sell-price, sell-enabled, max-purchase, enabled, permission (`-` clears) |
| `/centricxmc reload\|status\|debug` | `/cxmc` | `centricxmc.admin.reload` / `.status` / `.debug` | Administration |

Shop clicks: left-click an item to buy, right-click to sell (when enabled).
| `/spawn` | | `centricxmc.spawn.use` | Teleport to the server spawn |
| `/setspawn` | | `centricxmc.spawn.set` | Save your position as the spawn (writes spawn.yml) |

## Worth & selling (Phase 2)
| Command | Aliases | Permission | Description |
|---|---|---|---|
| `/worth [hand\|item\|reload]` | `/prices` | `centricxmc.worth.use` | Price browser; price of held/named item |
| `/sell` | | `centricxmc.sell.use` | Drop-in sell menu |
| `/sellhand [amount\|all]` | | `centricxmc.sell.hand` | Sell the held item |
| `/sellall` | | `centricxmc.sell.all` | Sell everything sellable (confirmation menu by default) |
| `/sellhistory [player] [page]` | | `centricxmc.sell.history` (`.others` for other players) | Sale history |
| `/sellmulti` | `/sellmultiplier` | `centricxmc.sell.multi` | Your multipliers per category |
| `/sellprogress` | | `centricxmc.sell.progress` | Progress to the next bonus tier |
| `/topsell [sellers\|items\|stats]` | `/sellstats` | `centricxmc.sell.top`; items/stats need `centricxmc.sell.admin` | Leaderboards / statistics |
| `/addmoney /removemoney /setmoney <player> <amount>` | | `centricxmc.economy.admin` | Same as `/money give\|take\|set` |
