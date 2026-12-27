# Lootin

Lootin gives players separate loot from the same loot container. This branch updates the original plugin for modern Paper while retaining its original gameplay model and configuration.

## Target platform

- Minecraft Java 26.4.1 and later compatible releases
- Paper API 26.4.1
- Java 25
- Gradle 9.2.1

The 26.4.1 Paper API dependency currently targets the published beta build. Treat this branch as a test build until the server-side tests below have passed.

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

The shaded plugin JAR is written to `build/libs/`.

## Required test pass before public deployment

1. Open naturally generated loot chests from multiple player accounts; each player must receive their own loot.
2. Test vanilla structures and datapack/custom loot tables.
3. Test single chests, double chests, trapped chests, barrels and chest minecarts.
4. Restart the server and verify each player's loot is unchanged.
5. Test refill timing, blacklists, hoppers, explosions, break permissions and WorldGuard regions.
6. Test optional integrations individually on the exact versions installed on the server.

Do not deploy this branch to a live public server until those checks pass on a staging copy of the world.
