# FireOptimizer

A server optimization plugin for Paper and Folia. It finds lag machines (redstone clocks, TNT cannons, duplicators, mob grinders, entity piles), tells staff where they are, and can freeze them without destroying anything.

Most things are handled from an in-game menu, so you rarely need to edit config files by hand.

## Compatibility

| | |
|---|---|
| Software | Paper and Folia (one jar for both) |
| Paper | 1.21.11 - 26.3 |
| Folia | 1.21.11 - 26.3 |
| Java | 21 for 1.21.x, 25 for 26.x |

## Installation

1. Put the jar in `plugins/`.
2. Start the server. The Discord library (JDA) is downloaded on first start, so the server needs internet access.
3. Run `/fireoptimizer gui`.

The default settings are meant to be safe for most servers.

## What it does

**Lag machine detection.** Watches redstone and hopper clocks, pistons, observers, dispensers, droppers, TNT, falling blocks, fluids, mob grinders, auto-crafters and armor stand setups. A machine is only flagged when it actually hurts performance. Alerts include the world, coordinates, reason and the likeliest owner. The owner is only a hint for staff, and nobody is punished based on it.

**Freezing.** A frozen machine stops lagging and can be restored exactly as it was. Frozen machines survive restarts and reloads. You can freeze automatically or review each one first, teleport to a machine, inspect it, or mark a false positive with `/fopt override <id>`. Removals are logged and can be rolled back.

**Adaptive optimization.** Limits tighten when TPS drops and relax when it recovers. There are four profiles (balanced, performance, extreme, custom) and an optional TPS protection that can switch redstone off when the server is struggling.

**Entity and item control.**
- Mob limiter: stops spawns in chunks that already have too many mobs.
- Entity minimizer: merges items and XP orbs, trims piles, removes surplus mobs. Named, tamed, leashed and ridden mobs are left alone.
- Smart Clear: when one chunk is full of dropped items, nearby players get a countdown and only that chunk is cleaned. Valuable items are kept.
- TNT compression: TNT that ignites in the same spot becomes one entity with a larger blast.
- Gravity optimizer: caps falling blocks per chunk and world without deleting them, and limits block damage from TNT spam.
- Armor stand guard, arrow cleanup, fireball cleanup, vehicle limiter, decoration limiter and spawner throttle.

**Optional tuners (off by default).** Mob AI culling, dynamic simulation distance, view distance scaler, villager lobotomizer, ender pearl guard and fire throttle. All of them are reversible.

**Redstone control.** Global and per-world switches that hold redstone, pistons, dispensers and droppers still without breaking anything, plus hopper protection and a bypass permission for staff.

**Monitoring.** A live TPS / MSPT / RAM boss bar, a list of the busiest chunks, performance, chunk, entity and memory reports, and a log file with daily rotation.

**Menu.** `/fireoptimizer gui` opens a native dialog menu with pages for Performance, Machines, Redstone, Worlds and Warnings, plus a Settings page that edits `config.yml` live. Each button can be hidden or locked behind its own permission.

**Alerts.** Chat, broadcast or actionbar alerts with an optional sound, and Discord alerts through any number of webhooks and bots with customizable embeds, mentions and filters.

## Commands

The main command is `/fireoptimizer`, alias `/fopt`.

| Command | Description |
|---|---|
| `/fopt gui` | Open the menu |
| `/fopt status` | Server and plugin status |
| `/fopt performance` | TPS, MSPT and memory |
| `/fopt optimize` | Run an optimization pass now |
| `/fopt auto <on\|off>` | Toggle automatic optimization |
| `/fopt profile [name]` | Show or change the profile |
| `/fopt lag` | List confirmed lag machines |
| `/fopt scan` | Recent detections |
| `/fopt inspect <id>` | Inspect a machine |
| `/fopt freeze <id>`, `/fopt unfreeze <id>` | Freeze or restore a machine |
| `/fopt freezeall`, `/fopt unfreezeall` | Freeze or restore every detected machine |
| `/fopt tp <id>` | Teleport to a machine |
| `/fopt override <id>` | Mark a machine as a false positive |
| `/fopt redstone <on\|off\|status> [world]` | Switch redstone globally or per world |
| `/fopt protection <on\|off\|status>` | TPS protection |
| `/fopt chunks`, `/fopt entities`, `/fopt memory` | Statistics |
| `/fopt topchunks [count]` | Busiest chunks by entities |
| `/fopt bar` | Toggle the TPS / MSPT / RAM boss bar |
| `/fopt diagnose`, `/fopt profiler`, `/fopt history` | Diagnostics and removal history |
| `/fopt warnings` | Manage warning records |
| `/fo case [seconds] [note]` | Record a lag case and get a link to read it |
| `/fo web` | Get the link to the live web map |
| `/fo web grant <player> <viewer\|administrator>`, `/fo web revoke <player>` | Console only: give or remove web access |
| `/fo web list`, `/fo web logout [player]` | Console only: list access, or log browsers out |
| `/fopt reload` | Reload `config.yml`, the language file and `discord.yml` |

## Permissions

All default to op.

| Permission | Allows |
|---|---|
| `fireoptimizer.admin` | Everything below, plus Settings pages and reload |
| `fireoptimizer.gui` | Open the menu |
| `fireoptimizer.optimize` | Optimize, auto mode, profiles |
| `fireoptimizer.redstone` | Redstone switches |
| `fireoptimizer.protection` | TPS protection |
| `fireoptimizer.warnings` | Warning records |
| `fireoptimizer.alerts` | Receive lag machine alerts |
| `fireoptimizer.case` | Record and upload lag cases with `/fo case` |
| `fireoptimizer.web` | Get the live web map link with `/fo web` |
| `fireoptimizer.teleport` | Teleport to machines from the menu |
| `fireoptimizer.bypass` | Bypass redstone and removal protection near this player (default: nobody) |

## Configuration

Files in `plugins/FireOptimizer/`:

| File | Contents |
|---|---|
| `config.yml` | All settings |
| `lang/<code>.yml` | All player and staff text, including the Discord embed text (`en_us`, `fr_fr`, `es_es`, `de_de`, `pt_br`; pick one with `language:` in `config.yml`) |
| `discord.yml` | Discord webhooks, bots, embeds, mentions, filters |
| `logs/latest.log` | Plugin log, older logs archived as `.log.gz` |
| `data/` | Runtime data such as frozen machines |

New config keys are added automatically when you update, and your values are kept.

### Discord

1. In `discord.yml`, set `enabled: true`.
2. For a webhook, paste its URL under `webhooks.main` and set `enabled: true`. For a bot, add the token and channel IDs under `bots.main`.
3. Run `/fopt reload`.

Message text accepts these placeholders: `{player} {world} {x} {y} {z} {location} {reason} {id} {status} {frozen} {server} {time} {date}`.

## Folia

Chunk-based cleaners (Smart Clear, Armor Stand Guard, Entity Minimizer, Arrow Cleanup, item cleanup, villager lobotomizer) run per region. Mob AI culling, dynamic simulation distance, safe chunk unloading and the per-type entity breakdown in world samples are not available on Folia. Folia has no global TPS, so the plugin estimates the slowest player region's TPS/MSPT from how late a 1-tick task runs in it.

## FAQ

**Does it delete farms?** No. Machines are frozen, not removed. Item and mob cleanup only touches surplus items and mobs that would despawn anyway.

**Will it flag my iron farm?** Only if it hurts server performance. You can mark false positives with `/fopt override <id>`.

**Does it punish players?** By default it only alerts staff.

## Lag cases

`/fo case [seconds] [note]` records the server for a while (30 seconds by default, 5 to 300) and uploads a case. You get a clickable link to the case page, which is also printed in the console.

A case holds:
- the time of every tick, drawn as a heat line you can drag across to read one stretch;
- TPS, MSPT, memory and CPU for every second;
- the lag machines and busy chunks FireOptimizer caught, with coordinates;
- the worlds (chunks, players, mobs, items, villagers, projectiles), server details and every plugin with its version.

Anyone with the link can read the case. Cases are deleted 30 days after they are recorded, or sooner by whoever uploaded them. The raw data is available as JSON from the case page.

Cases go to https://fireoptimizer.srein.xyz. That address is set in the jar's `plugin.yml`, not `config.yml`, so it can't be changed on the server. Needs the `fireoptimizer.case` permission.

```yaml
# plugin.yml
cases:
  enabled: true
  default-seconds: 30   # 5-300
```

## Live web map

`/fo web` gives you a link to a live dashboard in your browser: a top-down map of your worlds with lag machines and players marked on it, plus the Overview, Machines, Worlds and Redstone pages from the in-game menu.

The link alone grants nothing. Access works like this:

1. From the **console**, grant a player a role: `/fo web grant <player> <viewer|administrator>`.
2. That player must be online, runs `/fo web`, and opens the link.
3. The browser shows a code. The player types it into the in-game dialog to approve that browser.
4. The login lasts 60 minutes. Changing or removing someone's role logs them out.

| Role | Can do |
|---|---|
| `viewer` | Watch the map, machines, worlds and performance |
| `administrator` | Everything a viewer can, plus freeze or unfreeze machines, optimize, clean up items, switch redstone, change settings, reset warnings, teleport and reload |

Admin actions use the same managers as the in-game dialogs, so they behave the same way. Use `/fo web list` to see who has access and `/fo web logout [player]` to end sessions.

The map only draws chunks that are already generated. It never generates terrain, and it renders a few chunks at a time so the server is not slowed down. The page address is set in `plugin.yml`, like the case upload address.

```yaml
# plugin.yml
web:
  enabled: true
  session-minutes: 60    # how long one approved login lasts
  chunks-per-pass: 4     # map render speed (a pass runs every 2 ticks)
```

Needs the `fireoptimizer.web` permission.

## License

GPLv3.

FireOptimizer is forked from [kz-plugins](https://github.com/kzplugins55/kz-plugins), which is licensed under the BSD 3-Clause License. Its copyright notice and license are kept in [`LICENSE-KZOPTIMIZER`](LICENSE-KZOPTIMIZER).

## Credits

Author: firesmasher ([firesmasher-c6](https://github.com/firesmasher-c6)). Originally based on KZOptimizer by KAIZEN, now its own codebase.

Built with AI assistance: much of the code was written together with [Claude](https://claude.ai) (Anthropic). firesmasher directs the project, reviews, tests and maintains it.

- Website: https://fireoptimizer.srein.xyz
- Modrinth: https://modrinth.com/plugin/fireoptimizer
- GitHub: https://github.com/firesmasher-c6
- X: https://x.com/FireSmasher
- YouTube: https://youtube.com/@FireSmasher
