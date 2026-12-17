# Changelog

All notable changes to FireOptimizer are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versions use the scheme `<FireOptimizer version>+<KZOptimizer version it descends from>`.
## [1.1.2+1.1.3]

## Changed
- Changed **FireOptimizer** url to `https://fireoptimizer.go.altare.global`

## [1.1.1+1.1.3]

### Fixed
- **Folia:** machine analysis (the block flood-fill) now runs on the region that owns the machine instead of the global thread, and skips chunks owned by another region.
- **Folia:** the redstone, hopper, block-activity, item and chunk detectors, the chunk governor, chunk optimizer, entity governor, warning manager and lag-machine state are now thread-safe. Events from different regions could corrupt them.
- **Folia:** KICK and BAN detection actions run on the player's own thread.
- **Folia:** `/fo topchunks` reads each chunk on its own region instead of failing.
- **Folia:** item cleanup no longer miscounts removals across regions.
- **Folia:** TPS and MSPT were fixed at 20 / 0. They are now estimated from the slowest player region, so TPS-based protections and auto-optimization work.
- Freezing a machine from a command or the web page no longer fails when its blocks sit in another region.
- Chunk mitigation checks no longer scan the whole table on every redstone and hopper event.

### Changed
- Servers without Paper's Dialog API (before 1.21.6) start without the dialog menu and web viewer, and use text commands, instead of throwing errors.
- Removed the bundled `messages.yml`. All text lives in `lang/<code>.yml`; an old `messages.yml` on a server is still moved to `lang/en_us.yml` once.
- README credits Claude (Anthropic) for AI assistance and links the website and Modrinth page.

### Known limits on Folia
- Per-world mob and item counts only report totals, so the per-world mob and item limits do not trigger there.
- Mob AI culling, dynamic simulation distance and safe chunk unloading stay disabled.

## [1.1.0+1.1.3] - 2026-12-10

### Added
- **Live web map** (`/fo web`): a browser dashboard with a top-down map of every generated chunk, lag machines and players marked on it, and Overview, Machines, Worlds and Redstone pages. The map never generates terrain and renders a few chunks at a time (`web.chunks-per-pass` in `plugin.yml`).
- Web access is granted from the console with `/fo web grant <player> <viewer|administrator>` and removed with `/fo web revoke <player>`. `/fo web list` shows who has access and `/fo web logout [player]` ends sessions.
- Browsers are approved in game: the page shows a code, and a granted player who is online types it into a dialog. Logins last `web.session-minutes` (60) and a changed role always needs a fresh login.
- Administrators can freeze, unfreeze, freeze all, optimize, clean up items, switch redstone, edit settings, reset warnings, teleport and reload from the web page, through the same managers as the in-game dialogs.
- Permissions `fireoptimizer.case` and `fireoptimizer.web`.
- Lag case pages: a tick heat line you can drag across, per-second TPS, MSPT, memory and CPU, lag machines, busy chunks, worlds, server details and plugins, with a JSON download. Cases are deleted after 30 days, or sooner by whoever uploaded them.
- `/fo case [seconds] [note]` records every tick for 5 to 300 seconds, plus TPS, MSPT, memory and CPU each second, then uploads it with the lag machines, busiest blocks and chunks, worlds and plugins, and replies with a link to read it in the browser. Uploads go to fireoptimizer.srein.xyz, set under `cases:` in the jar's plugin.yml so servers can't change it; permission `fireoptimizer.case`.
- `/fo` as a short alias for `/fireoptimizer` (next to `/fopt`).
- `LICENSE-KZOPTIMIZER`: the BSD 3-Clause notice of the upstream [kz-plugins](https://github.com/kzplugins55/kz-plugins) project this plugin is forked from.

## [1.0.0+1.1.3] - 2026-12-09

First public release of FireOptimizer, a rewrite of KZOptimizer by KAIZEN into its own codebase.

### Added
- Paper **1.21.6 - 26.3** and Folia **1.21.11 - 26.3** support in a single jar.
- Native in-game dialog menu (`/fireoptimizer gui`): main board, Machines, Redstone, Performance, Worlds, Warnings and a Settings hub that edits `config.yml` live.
- Gravity optimizer: caps falling blocks (sand, gravel, concrete powder, anvils) per chunk and world without deleting them, and limits block damage from TNT spam.
- New lag machine detectors: TNT, falling blocks, fluids, mob grinders and auto-crafters (`lag-detection.extra-detectors.*`).
- Armor stand guard: detects crammed armor stands and bubble-column / pusher machines, with alert and trim modes.
- TNT compression, entity minimizer, mob limiter, Smart Clear (per-chunk item clearing with countdown), arrow cleanup and fireball cleanup.
- Optional tuners (off by default): mob AI culling, dynamic simulation distance, view distance scaler, villager lobotomizer, vehicle limiter, decoration limiter, spawner throttle, ender pearl guard and fire throttle.
- Live TPS / MSPT / RAM boss bar (`/fireoptimizer bar`) and `/fireoptimizer topchunks`.
- Discord alerts with multiple webhooks and bots, custom embeds, mentions and per-target filters (`discord.yml`).
- Commands `freezeall`, `unfreezeall` and `tp <id>`, with Freeze all / Unfreeze all buttons in the Machines dialog.
- Permission `fireoptimizer.teleport`.
- Minecraft-style log files with daily and size-based rotation and gzip archiving.
- Frozen machines are saved to `frozen.yml` and restored on restart (`freeze.persist`).

### Changed
- Machine IDs are now readable: `<world>-<x>.<y>.<z>-<chunkX>-<chunkZ>`.
- Faster detection scans (`lag-detection.scan-interval-ticks`) that skip idle servers.
- Settings that sat in sections the plugin never read (`chunks.*`, `items.*`, `hopper-protection.*`, `redstone.max-updates-per-window`) moved to `lag-detection.*` / `redstone.*`, and existing values are carried over.
- An existing `message.yml` is renamed to `messages.yml` on first start; new keys are added to both files automatically.
- Runtime data moved into `plugins/FireOptimizer/data/`; old copies are moved there automatically.
- All code now lives in the `dev.firesmasher.fireoptimizer` package.

### Fixed
- Redstone switches are now actually enforced.
- Frozen machines survive `/fireoptimizer reload`.
- Hopper protection was configured but never applied; it is now enforced.

[Unreleased]: https://github.com/firesmasher-c6/FireOptimizer/compare/v1.1.1+1.1.3...HEAD
[1.1.1+1.1.3]: https://github.com/firesmasher-c6/FireOptimizer/compare/v1.0.0+1.1.3...v1.1.1+1.1.3
[1.0.0+1.1.3]: https://github.com/firesmasher-c6/FireOptimizer/releases/tag/v1.0.0+1.1.3