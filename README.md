# FireOptimizer

A server optimization plugin for Paper and Folia. It finds lag machines (redstone clocks, TNT cannons, duplicators, mob grinders, entity piles), tells staff where they are, and can freeze them without destroying anything.

Most things are handled from an in-game menu, so you rarely need to edit config files by hand.

## Compatibility

| | |
|---|---|
| Software | Paper and Folia (one jar for both) |
| Paper | 1.21.6 - 26.3 |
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
| `/fopt reload` | Reload `config.yml`, `messages.yml` and `discord.yml` |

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
| `fireoptimizer.teleport` | Teleport to machines from the menu |
| `fireoptimizer.bypass` | Bypass redstone and removal protection near this player (default: nobody) |

## Configuration

Files in `plugins/FireOptimizer/`:

| File | Contents |
|---|---|
| `config.yml` | All settings |
| `messages.yml` | All player and staff text, including the Discord embed text |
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

Chunk-based cleaners (Smart Clear, Armor Stand Guard, Entity Minimizer, Arrow Cleanup, item cleanup, villager lobotomizer) run per region. Mob AI culling, dynamic simulation distance, safe chunk unloading and the per-type entity breakdown in world samples are not available on Folia. Folia has no global TPS, so the plugin reports 20 TPS there.

## FAQ

**Does it delete farms?** No. Machines are frozen, not removed. Item and mob cleanup only touches surplus items and mobs that would despawn anyway.

**Will it flag my iron farm?** Only if it hurts server performance. You can mark false positives with `/fopt override <id>`.

**Does it punish players?** By default it only alerts staff.

## License

GPLv3.

## Credits

Made by firesmasher. Originally based on KZOptimizer by KAIZEN, now its own codebase.

- GitHub: https://github.com/firesmasher-c6
- X: https://x.com/FireSmasher
- YouTube: https://youtube.com/@FireSmasher
