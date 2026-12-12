# Configuration

Every file is commented. Missing keys fall back to the defaults bundled in the jar.

| File | Purpose |
|---|---|
| `config.yml` | Debug flag, click cooldown, cache sweep interval |
| `database.yml` | sqlite/mysql, table prefix, backup before migration |
| `economy.yml` | Currency symbol/format, starting balance, max balance, pay limits, baltop, history |
| `shop.yml` | All categories, items, prices, slots, pages, permissions |
| `menus.yml` | Menu look: filler, buttons, quantity menu layout |
| `messages.yml` | Every message (MiniMessage) |
| `sounds.yml` | Menu/shop/pay sounds |

Redstone item example (`shop.yml`):
```yaml
categories:
  redstone:
    items:
      observer:
        material: OBSERVER
        slot: 12
        page: 1
        buy-price: 55
        sell-enabled: true
        sell-price: 14
        max-purchase: 2304
        permission: ""
        enabled: true
```
Invalid entries are skipped and reported in the console; `/centricxmc reload` keeps the old settings if a file is broken.
Not yet present (later stages): keys, kits, crates, worth, spawners, teams, homes, rtp, auction-house, orders,
scoreboard, tablist, player-settings, placeholders, permissions.yml.

## spawn.yml
`world` (folder name), `x y z yaw pitch`, `teleport.first-join / every-join / on-respawn`,
`protection.enabled`, `world-settings.peaceful`. Reload applies changes; `/setspawn` edits the position for you.

## worth.yml
`categories.<id>`: `display-name`, `icon`, `prices: MATERIAL: price`. Price 0 = unsellable. A material may appear once. Errors skip the entry and make a reload fail (old values stay).

## sell.yml
`mode` (confirm|close), `sell-all.*`, `sell-hand.*`, `multipliers` (default, max, ranks with permission + multiplier),
`progress` (tiers of lifetime earnings per category -> additive bonus, optional per-category tiers),
`shop-sync` (warn|use-worth), `history.page-size`, `top.entries`.
Final multiplier = min(max, highest granted rank + progress bonus of the item's category). Each line pays floor(price x amount x multiplier).
