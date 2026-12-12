# Permissions

| Node | Default | Description |
|---|---|---|
| `centricxmc.admin` | op | All admin nodes below |
| `centricxmc.admin.reload` | op | /centricxmc reload |
| `centricxmc.admin.status` | op | /centricxmc status |
| `centricxmc.admin.debug` | op | /centricxmc debug |
| `centricxmc.economy.balance` | true | /balance, /money |
| `centricxmc.economy.balance.others` | true | View other players' balance |
| `centricxmc.economy.pay` | true | /pay |
| `centricxmc.economy.baltop` | true | /baltop |
| `centricxmc.economy.history` | true | Own transaction history |
| `centricxmc.economy.admin` | op | give/take/set/stats, others' history |
| `centricxmc.shop.use` | true | Open shop, buy, sell |
| `centricxmc.shop.edit` | op | /shopedit |

Category and item permissions are whatever you write in `shop.yml` (`permission:`). Empty means everyone.
| `centricxmc.spawn.use` | true | /spawn |
| `centricxmc.spawn.set` | op | /setspawn |
| `centricxmc.spawn.build` | op | Build/break in the protected spawn world |

## Worth & selling
| Permission | Default | Use |
|---|---|---|
| `centricxmc.worth.use`, `.sell.use`, `.sell.hand`, `.sell.all`, `.sell.history`, `.sell.multi`, `.sell.progress`, `.sell.top` | true | The matching commands |
| `centricxmc.sell.history.others`, `centricxmc.sell.admin` | op | Other players' history; /topsell items & stats |
| `centricxmc.sell.multiplier.vip / .mvp / .pvp / .immortal` | false | Rank multipliers; give them with your permissions plugin (names/values in sell.yml) |
