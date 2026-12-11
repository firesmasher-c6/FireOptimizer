# FireOptimizer 1.1.1+1.1.3

The first public release of **FireOptimizer**: find lag machines, freeze them, and keep your server running at 20 TPS.

## Unreleased changes
- **Folia fixes:** lag machine analysis runs on the owning region, detectors and managers are thread-safe, kick/ban run on the player's thread, `/fo topchunks` works, and TPS/MSPT are estimated from the slowest player region instead of being fixed at 20.
- Servers older than 1.21.6 run without the dialog menu and web viewer and fall back to text commands.
- `messages.yml` is removed; all text is in `lang/<code>.yml` (an old `messages.yml` is migrated automatically).
- Still not on Folia: mob AI culling, dynamic simulation distance, safe chunk unloading and per-type world entity counts.

## Highlights
- **Lag machine detection** for redstone and hopper clocks, pistons, TNT cannons, falling-block duplicators, mob grinders, auto-crafters and armor stand machines.
- **Freeze, don't delete**: frozen machines can be restored at any time and survive restarts.
- **Native in-game menu** (`/fopt gui`) with a live Settings editor.
- **Entity control**: mob limiter, entity minimizer, per-chunk Smart Clear, TNT compression and a gravity optimizer.
- **Discord alerts** with webhooks, bots and custom embeds.
- Live **TPS / MSPT / RAM boss bar** and top chunks.
- **Lag cases** (`/fo case`): record every tick for up to 5 minutes and get a link to read it in your browser, with a heat line, lag machines, busy chunks, worlds and plugins.
- **Live web map** (`/fo web`): a browser dashboard with a map of your worlds, machines and players, and admin controls for freezing, optimizing and settings. Access is granted from the console and approved in game with a code.

## Lag cases
Run `/fo case [seconds] [note]` while the lag is happening. The server records every tick plus TPS, MSPT, memory and CPU each second, uploads the case, and gives you a link. Anyone with the link can read it. Cases are deleted after 30 days, or sooner by whoever uploaded them. Needs `fireoptimizer.case`.

## Live web map
1. In the console: `/fo web grant <player> <viewer|administrator>`.
2. The player runs `/fo web` while online and opens the link.
3. They type the code the browser shows into the in-game dialog.

Viewers can watch the map, machines, worlds and performance. Administrators can also freeze, optimize, clean up, switch redstone, change settings and teleport. Logins last 60 minutes. The map only draws chunks that already exist and never generates terrain. Needs `fireoptimizer.web`.

## Compatibility
- **Paper** 1.21.6 - 26.3
- **Folia** 1.21.11 - 26.3
- **Java** 21 (1.21.x) or Java 25 (26.x)

## Installation
1. Download `FireOptimizer-1.1.1+1.1.3.jar` below.
2. Put it in your `plugins/` folder and start the server (the Discord library downloads itself on first start).
3. Run `/fireoptimizer gui`.

## Upgrading from KZOptimizer / older builds
- `message.yml` is renamed to `messages.yml` automatically.
- New config keys are added for you and old values are carried over.
- Runtime data is moved into `plugins/FireOptimizer/data/`.

## Known limitations
- Folia: mob AI culling, dynamic simulation distance and safe chunk unloading are unavailable, and TPS is reported as a healthy 20.
- Some long diagnostic commands (profiler, diagnose, history) still print text built into the plugin rather than from `messages.yml`.

Full changes: see [CHANGELOG.md](CHANGELOG.md).

**License:** GPLv3
