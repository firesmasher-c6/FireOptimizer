# Changelog

All notable changes to FireOptimizer are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versions use the scheme `1.0.0+<KZOptimizer version it descends from>`.

## [Unreleased]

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

[Unreleased]: https://github.com/firesmasher-c6/FireOptimizer/compare/v1.0.0+1.1.3...HEAD
[1.0.0+1.1.3]: https://github.com/firesmasher-c6/FireOptimizer/releases/tag/v1.0.0+1.1.3
