# Lootin

Lootin gives players separate loot from the same loot container. This branch updates the original plugin for modern Paper while retaining its original gameplay model and configuration.

## Target platform

- Minecraft Java 26.4.1 and later compatible releases
- Paper API 26.4.1
- Java 25
- Gradle 9.2.1

Minecraft 26.4.1 is the target stable game release. The Paper API artifact used to compile against it carries Paper's build-specific beta suffix; that artifact label does not mean the Minecraft 26.4.1 game release is experimental. This port has passed compilation and a Paper 26.4.1 startup smoke test, but full staging-server gameplay verification is still outstanding.

## Branding

Operators and players with `lootin.admin` receive a short join message identifying Lootin, crediting FishCrazy004, and directing issues to `just_jake` on Discord. The permission defaults to operators.

## Automatic updates

- Stable releases are checked at server startup when `auto-update: true` (the default).
- The updater downloads only release assets hosted through GitHub HTTPS, verifies the JAR against the release's `SHA256SUMS.txt`, checks that the archive contains `plugin.yml`, and stages it in Paper's `plugins/update/` directory.
- Paper installs the staged JAR on the next full server restart. The updater does not replace a running plugin or reload it.
- No recurring background check is performed; a newly published release is detected on the next server startup.
- Disable with `auto-update: false` in `plugins/Lootin/config.yml`.

## Behaviour to preserve

- Per-player loot for naturally generated chests, trapped chests, double chests, barrels and chest minecarts.
- Vanilla loot tables and datapack-provided loot tables.
- Independent player inventories for each loot container, persisted across restarts.
- The original refill/auto-replenish and world-specific configuration.
- Original commands, permissions, blacklist options and inventory protections.
- Container break/explosion protection, hopper extraction protection and WorldGuard access control.
- Per-player Elytra item frames in End City ships.
- Optional integrations for supported versions of CustomStructures, Oh The Dungeons You'll Go, BetterStructures, PlaceholderAPI, ProtocolLib and other compatible server plugins.
- Lossless JustLootIt container migration after JustLootIt has been removed.

Optional integrations are only available when the corresponding third-party plugin itself supports the server's Minecraft version. The legacy RealisticWorldGenerator 4.x plugin does not support Minecraft 1.18+, so its old adapter is excluded from this modern build.

## Build

Use JDK 25 and Gradle 9.2.1:

```bash
gradle --no-daemon clean build
```

The shaded plugin JAR is written to `build/libs/`. CI verifies that exactly one Lootin JAR is produced and that it contains `plugin.yml`; the Paper smoke test checks that Paper can load and enable it.

## Required gameplay test pass before stable deployment

Run these checks on a staging copy of the world and with at least two player accounts:

1. Open naturally generated loot chests from multiple player accounts; each player must receive their own loot.
2. Test vanilla structures and datapack/custom loot tables.
3. Test single chests, double chests, trapped chests, barrels and chest minecarts.
4. Restart the server and verify each player's loot is unchanged.
5. Test refill timing, blacklists, hoppers, hopper minecarts, explosions, break permissions and WorldGuard regions.
6. Test Elytra item frames and each optional integration individually on the exact versions installed on the server.
7. Confirm an update is staged only after a stable GitHub Release is published, then confirm Paper replaces the JAR after a full restart.

A successful compile or Paper startup is not proof of full gameplay compatibility. This build is suitable for controlled staging evaluation, not yet a verified stable production deployment. Do not deploy it to a live public server until these checks pass.

## Attribution and security

Original Lootin contributors are credited in the project metadata and `NOTICE.md`. Security reports should follow `SECURITY.md`. Public source can be forked or copied; use the applicable license and repository access controls rather than relying on technical anti-copying measures.
