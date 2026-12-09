# FireOptimizer 1.0.0+1.1.3

The first public release of **FireOptimizer**: find lag machines, freeze them, and keep your server running at 20 TPS.

## Highlights
- **Lag machine detection** for redstone and hopper clocks, pistons, TNT cannons, falling-block duplicators, mob grinders, auto-crafters and armor stand machines.
- **Freeze, don't delete**: frozen machines can be restored at any time and survive restarts.
- **Native in-game menu** (`/fopt gui`) with a live Settings editor.
- **Entity control**: mob limiter, entity minimizer, per-chunk Smart Clear, TNT compression and a gravity optimizer.
- **Discord alerts** with webhooks, bots and custom embeds.
- Live **TPS / MSPT / RAM boss bar** and top chunks.

## Compatibility
- **Paper** 1.21.6 - 26.3
- **Folia** 1.21.11 - 26.3
- **Java** 21 (1.21.x) or Java 25 (26.x)

## Installation
1. Download `FireOptimizer-1.0.0+1.1.3.jar` below.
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
