<img src="assets/icon.svg" width="64" height="64" alt="">

# AntiESP

AntiESP is a server-side (common) Fabric mod for **Minecraft 1.21.11 and every
stable 26.x release (26.1 through 26.4.1)**, plus a matching Paper/Leaf 1.21.11
plugin. It hides real ores and real storage from Xray/BlockESP/StorageESP and
floods client-side ESP mods with fake, invisible decoys for players, mobs,
dropped items, buried ores/blocks and storage block entities.

Normal clients cannot see the decoys:

- player decoys are invisible `RemotePlayer` entities;
- fake mobs are invisible living entities;
- fake item entities are buried inside solid blocks;
- fake ores/blocks and storage blocks replace enclosed solid blocks only on the
  target viewer's connection and are restored when cleared, expired or out of
  range.

Everything is configurable in `config/antiesp.json` (Fabric) or
`plugins/AntiESP/antiesp.json` (Paper/Leaf). All values are sanitized to safe
ranges on load.

## What it counters

### Player ESP / tracers

PlayerESP, Meteor's PlayerESP/Tracers and similar mods draw non-local `Player`
entities, often regardless of tab-list visibility, metadata or whether the player
exists on the server. AntiESP emits the normal server spawn sequence directly to
one viewer:

1. `ClientboundPlayerInfoUpdatePacket` with `ADD_PLAYER`, `INITIALIZE_CHAT` and
   a random profile carrying a real signed Mojang skin texture.
2. `ClientboundAddEntityPacket` with `EntityType.PLAYER` (a real `RemotePlayer`).
3. `ClientboundSetEntityDataPacket` with invisibility, optional sneaking, health
   and skin-part metadata.
4. `ClientboundUpdateAttributesPacket` with the vanilla player attribute set so
   attribute-based filters do not see a bare entity.
5. Ground-snapped waypoint wandering with realistic `PosRot`/`Rot` movement
   packets, `onGround` flags, separate body/head yaw, pauses, idle look-around,
   crouch toggles and arm swings.

Player decoys are placed in weighted near/mid/far radius bands, can be below or
above the viewer, and frequently spawn in side-by-side clusters. Names, skins,
latency, health, game mode and lifetimes are randomized within config bounds.
Set `playerWander=false` to use the legacy viewer-orbit movement instead of
ground-anchored wandering.

### Mob ESP / tracers

Fake living mobs from `mobTypes` spawn at plausible ground positions around the
viewer and wander around independent spawn anchors with randomized speed,
waypoints, pauses and idle head turns instead of orbiting or staring at the
viewer. They are sent only to the viewer as invisible living entities with
health metadata; when `mobInvisible` is true, mobs whose eye layers render even
while invisible (spiders, cave spiders, endermen, phantoms, breezes) are skipped
automatically, and decoys only pick mobs that fit the current dimension (Nether-only
mobs such as piglins, hoglins and blazes are excluded in the Overworld). ESP mods that
filter by entity type, list nearby living entities,
or ignore invisibility (as Meteor's EntityESP/Tracers can) see them as extra
mobs. Set `mobWander=false` to use the old viewer-orbit movement.

### Item ESP

Fake `ItemEntity` spawns with configurable stacks from `itemTypes`. By default
they are buried inside enclosed solid blocks, so normal clients do not see them
floating in the open while item ESP / chest-loot style scanners still receive
their positions and item metadata.

### Block ESP / Xray

Fake ores and other solid blocks from `blockTypes` are sent as client-side
`ClientboundBlockUpdatePacket` overrides at buried, enclosed solid block
positions. Normal clients see ordinary terrain; block ESP/Xray modules see
extra ore blocks. The original server block is never modified and is restored
on the viewer's connection when the decoy is cleared, expires or leaves range.

### Storage ESP / chest finders

Fake storage blocks from `storageTypes` are sent as client-side block updates
plus a `ClientboundBlockEntityDataPacket` containing minimal NBT (`id`, `x`, `y`,
`z`, and optional randomized `Items`). Meteor StorageESP and similar block-entity
scanners pick up these chests, barrels, furnaces, shulkers and other containers.
The real world block is restored when the decoy ends.

### Real ore / storage masking (visibility-aware anti-Xray / anti-BlockESP / anti-StorageESP)

Decoys alone cannot stop Xray or BlockESP from finding real blocks, so AntiESP
also filters the packets sent to each player. With the default
`visibilityAwareMasking=true`, masking is line-of-sight aware: real ores and
storage blocks that the player can actually see stay visible and usable, while
occluded blocks (behind walls/terrain) are replaced with filler.

- On chunk packets, single block updates and multi-block updates, hidden real
  ores from `hiddenOreTypes` and hidden storage blocks from `hiddenStorageTypes`
  are initially masked with `oreMaskFiller` / `storageMaskFiller` (`auto` uses
  deepslate for `deepslate_*` ores, netherrack for nether ores/ancient debris
  and Nether storage, end_stone in the End, deepslate below y=0 and stone
  otherwise). Real block-entity data is removed from chunk packets and
  block-entity update packets are suppressed while the block is occluded.
- A budgeted server-thread raycast pass (`visibilityUpdateIntervalTicks`,
  `visibilityChecksPerTick`, up to `visibilityMaxDistance` blocks) tests
  exposed hidden blocks from the player's eye to any non-occluding face. Blocks
  in line of sight are revealed with their real block state and block-entity
  data; blocks that become occluded again are re-masked and their block entity
  data is removed. Breaking a wall or moving into line of sight reveals the
  real block while AntiESP remains enabled.
- Real entities (mobs, items, players) are culled the same way when
  `visibilityEntityCulling=true`: spawn packets for entities without line of
  sight are dropped and later sync/metadata/equipment packets for them are
  suppressed. Visible entities are restored with spawn + metadata + equipment +
  attributes packets, and are removed again if they become occluded. Entities
  behind walls are therefore hidden from EntityESP/Tracers while visible mobs
  stay normal.
- Fake ore/storage decoy packets and decoy entity packets are identity-marked
  and bypass the masker, so ESP mods still see the decoys.
- Setting `visibilityAwareMasking=false` restores the old global mask behavior
  (all real hidden ores/storage are masked regardless of line of sight).

The server world is untouched: containers and ores still exist and work on the
server. Visible real containers remain interactable while AntiESP is on. With
`visibilityAwareMasking=false` and `storageMaskBlockStates=true`, real
containers are visually replaced on the client everywhere; setting
`storageMaskBlockStates=false` only filters block-entity data/updates.

## Compatibility across 26.x

Minecraft changed packet and registry APIs across the 26.x line, so a small
build-time compatibility layer lives in `src/versions/`:

- `pre-26.2` (1.21.11 and 26.1.x): `EntityType.PLAYER`, legacy position sync and
  `ClientboundAnimatePacket` swing actions.
- `26.2`: `EntityTypes.PLAYER`, otherwise the same packet flow.
- `26.3`: `EntityTypes.PLAYER`, `ClientboundEntityPositionSyncPacket` with
  `PositionPath`, and `ClientboundSwingAnimationPacket`.
- `26.4`: same as 26.3 with the extra head-rotation field on the position-sync
  packet and relocated command permission constants.

The Paper/Leaf plugin targets 1.21.11 and mirrors the Fabric config/commands.

## Configuration

Fabric path: `config/antiesp.json`
Paper/Leaf path: `plugins/AntiESP/antiesp.json`

The file is generated with all defaults on first launch. Invalid/out-of-range
values are clamped and the sanitized file is written back.

### Global

| Field | Default | Description |
| --- | --- | --- |
| `enabled` | `true` | Master switch. |

### Player decoys

| Field | Default | Description |
| --- | --- | --- |
| `playersEnabled` | `true` | Enable fake player decoys. |
| `decoysPerPlayer` | `48` | Target player decoys per viewer (0-256). |
| `minRadius` | `2.5` | Closest orbit radius. |
| `nearRadius` | `7.0` | Upper edge of the near radius band. |
| `farRadius` | `15.0` | Upper edge of the mid band / start of far band. |
| `radius` | `24.0` | Maximum orbit radius (1-64). |
| `nearWeight` | `0.35` | Weight for spawning in the near band. |
| `midWeight` | `0.35` | Weight for the mid band. |
| `farWeight` | `0.30` | Weight for the far band. |
| `minHeight` | `-6.0` | Minimum vertical offset from viewer. |
| `maxHeight` | `10.0` | Maximum vertical offset from viewer. |
| `sideBySideChance` | `0.35` | Chance a spawn group is a side-by-side cluster. |
| `sideBySideMinCount` | `2` | Minimum players in a cluster. |
| `sideBySideMaxCount` | `5` | Maximum players in a cluster. |
| `sideBySideSpacing` | `0.7` | Base spacing between clustered players. |
| `sideBySideSpacingJitter` | `0.15` | Random spacing jitter. |
| `sideBySideHeightJitter` | `0.35` | Random height jitter inside a cluster. |
| `sideBySideRadiusJitter` | `0.35` | Random radial jitter inside a cluster. |
| `invisible` | `true` | Set vanilla invisibility on player decoys. |
| `listed` | `false` | Add player decoys to the viewer's tab list. |
| `updateIntervalTicks` | `2` | Position/rotation update interval. |
| `orbitSpeed` | `0.45` | Base angular orbit speed. |
| `orbitSpeedVariance` | `0.55` | Per-decoy speed variation (0-0.95). |
| `stationaryChance` | `0.35` | Chance a player decoy spawns stationary instead of orbiting. |
| `stationaryDriftRadius` | `0.75` | Maximum drift radius (blocks) for stationary decoys; `0` = completely fixed. |
| `orbitRadiusAmplitude` | `2.5` | Radial oscillation amplitude. |
| `orbitRadiusFrequencyMin` | `0.15` | Minimum radial oscillation frequency. |
| `orbitRadiusFrequencyMax` | `0.60` | Maximum radial oscillation frequency. |
| `bobAmplitudeMin` | `0.15` | Minimum vertical bobbing amplitude. |
| `bobAmplitudeMax` | `0.80` | Maximum vertical bobbing amplitude. |
| `bobFrequencyMin` | `0.6` | Minimum bobbing frequency. |
| `bobFrequencyMax` | `2.2` | Maximum bobbing frequency. |
| `pitchJitter` | `8.0` | Head pitch randomization in degrees. |
| `pitchMin` | `-60.0` | Minimum head pitch. |
| `pitchMax` | `60.0` | Maximum head pitch. |
| `playerHealth` | `20.0` | Health metadata sent for decoys. |
| `crouchChance` | `0.20` | Chance to use crouch/stand cycles. |
| `crouchToggleMinTicks` | `60` | Minimum crouch/stand duration. |
| `crouchToggleMaxTicks` | `300` | Maximum crouch/stand duration. |
| `actionIntervalMinTicks` | `40` | Minimum arm-swing interval. |
| `actionIntervalMaxTicks` | `240` | Maximum arm-swing interval. |
| `offhandSwingChance` | `0.25` | Chance an arm swing uses the off hand. |
| `latencyMin` | `15` | Minimum fake ping (ms). |
| `latencyMax` | `235` | Maximum fake ping (ms). |
| `adventureChance` | `0.125` | Chance a decoy uses adventure mode. |
| `skinPartsMin` | `0` | Minimum skin-part bitmask. |
| `skinPartsMax` | `127` | Maximum skin-part bitmask. |
| `skinPartsRequiredMask` | `64` | Bits always set in the skin mask. |
| `nameNumberChance` | `0.25` | Chance to append a random number to a name. |
| `nameMaxLength` | `16` | Maximum decoy name length (3-16). |
| `namePrefixes` | built-in list | Name prefixes. |
| `nameSuffixes` | built-in list | Name suffixes. |
| `spawnBatchPerTick` | `8` | Player decoys spawned per tick until target reached. |
| `decoyLifetimeSeconds` | `0` | Average churn lifetime (`0` = never expire). |
| `playerWander` | `true` | Wander around spawn anchors; `false` uses old viewer-orbit movement. |
| `playerGroundSnap` | `true` | Snap wandering players to solid terrain instead of floating in air/walls. |
| `playerWanderSpeed` | `0.15` | Player wander speed in blocks per tick (0.01-1.0). |
| `playerWanderRadius` | `6.0` | Patrol radius around each player's spawn anchor. |
| `playerPauseChance` | `0.35` | Chance to pause at a waypoint. |
| `playerPauseMinTicks` | `20` | Minimum waypoint pause in ticks. |
| `playerPauseMaxTicks` | `80` | Maximum waypoint pause in ticks. |
| `playerDespawnMargin` | `16.0` | Extra distance before wandering players despawn/respawn. |
| `skinTextures` | 10 signed textures | `value|signature` texture entries applied to fake player profiles; set `[]` for none. |

### Fake mobs

| Field | Default | Description |
| --- | --- | --- |
| `fakeMobsEnabled` | `true` | Enable fake living mobs. |
| `fakeMobsPerPlayer` | `16` | Target fake mobs per viewer (0-256). |
| `mobTypes` | 25 mob IDs | Allowed entity IDs (no spider/enderman by default). |
| `mobInvisible` | `true` | Set invisibility on fake mobs. |
| `mobHealth` | `20.0` | Health metadata. |
| `mobMinRadius` | `2.0` | Minimum spawn radius. |
| `mobRadius` | `20.0` | Maximum spawn radius / despawn radius. |
| `mobMinHeight` | `-5.0` | Minimum vertical offset / ground-search range. |
| `mobMaxHeight` | `10.0` | Maximum vertical offset / ground-search range. |
| `mobOrbitSpeed` | `0.25` | Base angular speed (only when `mobWander=false`). |
| `mobOrbitSpeedVariance` | `0.55` | Speed variation. |
| `mobOrbitRadiusAmplitude` | `1.5` | Radial oscillation amplitude (only when `mobWander=false`). |
| `mobBobAmplitude` | `0.3` | Vertical bobbing amplitude. |
| `mobBobFrequency` | `0.5` | Vertical bobbing frequency. |
| `mobPitchJitter` | `10.0` | Head pitch jitter. |
| `mobPitchMin` | `-60.0` | Minimum head pitch. |
| `mobPitchMax` | `60.0` | Maximum head pitch. |
| `mobUpdateIntervalTicks` | `2` | Movement update interval. |
| `mobSpawnBatchPerTick` | `4` | Spawns per tick until target reached. |
| `mobLifetimeSeconds` | `0` | Average churn lifetime (`0` = never expire). |
| `mobResendTicks` | `0` | Full despawn/respawn refresh interval (`0` = off). |
| `mobWander` | `true` | Wander around spawn anchors; `false` uses old viewer-orbit movement. |
| `mobGroundSnap` | `true` | Snap ground mobs to solid terrain instead of floating in air/walls. |
| `mobWanderSpeed` | `0.12` | Wander speed in blocks per tick (0.01-1.0). |
| `mobWanderRadius` | `6.0` | Patrol radius around each mob's spawn anchor. |
| `mobPauseChance` | `0.35` | Chance to pause at a waypoint. |
| `mobPauseMinTicks` | `20` | Minimum waypoint pause in ticks. |
| `mobPauseMaxTicks` | `80` | Maximum waypoint pause in ticks. |
| `mobDespawnMargin` | `16.0` | Extra distance before wandering mobs despawn/respawn. |

### Fake items

| Field | Default | Description |
| --- | --- | --- |
| `fakeItemsEnabled` | `true` | Enable fake item entities. |
| `fakeItemsPerPlayer` | `12` | Target fake items per viewer (0-256). |
| `itemTypes` | 14 item IDs | Allowed item IDs. |
| `fakeItemStackCountMin` | `1` | Minimum stack count. |
| `fakeItemStackCountMax` | `16` | Maximum stack count. |
| `fakeItemMinRadius` | `2.0` | Minimum radius. |
| `fakeItemRadius` | `16.0` | Maximum radius. |
| `fakeItemMinHeight` | `-8.0` | Minimum vertical offset. |
| `fakeItemMaxHeight` | `6.0` | Maximum vertical offset. |
| `fakeItemBury` | `true` | Place items inside solid blocks. |
| `fakeItemRequireEnclosed` | `true` | Require all six neighbors to be solid. |
| `fakeItemDespawnMargin` | `16.0` | Extra radius before despawning. |
| `fakeItemSpawnBatchPerTick` | `4` | Spawns per tick. |
| `fakeItemLifetimeSeconds` | `0` | Average churn lifetime (`0` = never expire). |
| `fakeItemResendTicks` | `100` | Despawn/respawn refresh interval (`0` = off). |

### Fake blocks (block ESP / Xray)

| Field | Default | Description |
| --- | --- | --- |
| `fakeBlocksEnabled` | `true` | Enable fake block overrides. |
| `fakeBlocksPerPlayer` | `24` | Target fake blocks per viewer (0-256). |
| `blockTypes` | 19 ore IDs | Allowed block IDs. |
| `fakeBlockMinRadius` | `3.0` | Minimum radius. |
| `fakeBlockRadius` | `24.0` | Maximum radius. |
| `fakeBlockMinHeight` | `-24.0` | Minimum vertical offset. |
| `fakeBlockMaxHeight` | `-2.0` | Maximum vertical offset. |
| `fakeBlockRequireSolid` | `true` | Require a solid original block. |
| `fakeBlockRequireEnclosed` | `true` | Require all six neighbors to be solid. |
| `fakeBlockDespawnMargin` | `16.0` | Extra radius before restoring. |
| `fakeBlockBatchPerTick` | `8` | Spawns per tick. |
| `fakeBlockResendTicks` | `100` | Block-update refresh interval (`0` = off). |
| `fakeBlockLifetimeSeconds` | `0` | Average churn lifetime (`0` = never expire). |

### Fake storage (StorageESP / chest finders)

| Field | Default | Description |
| --- | --- | --- |
| `fakeStorageEnabled` | `true` | Enable fake storage block entities. |
| `fakeStoragePerPlayer` | `12` | Target fake storage blocks per viewer (0-256). |
| `storageTypes` | 12 block IDs | Allowed container block IDs. |
| `fakeStorageMinRadius` | `3.0` | Minimum radius. |
| `fakeStorageRadius` | `20.0` | Maximum radius. |
| `fakeStorageMinHeight` | `-8.0` | Minimum vertical offset. |
| `fakeStorageMaxHeight` | `6.0` | Maximum vertical offset. |
| `fakeStorageRequireSolid` | `true` | Require a solid original block. |
| `fakeStorageRequireEnclosed` | `true` | Require all six neighbors to be solid. |
| `fakeStorageIncludeItems` | `true` | Include randomized `Items` NBT. |
| `fakeStorageItemCountMin` | `1` | Minimum loot entries (0-27). |
| `fakeStorageItemCountMax` | `12` | Maximum loot entries (0-27). |
| `storageLootItems` | 14 item IDs | Allowed loot item IDs. |
| `fakeStorageDespawnMargin` | `16.0` | Extra radius before restoring. |
| `fakeStorageBatchPerTick` | `4` | Spawns per tick. |
| `fakeStorageResendTicks` | `100` | Block-update/block-entity refresh interval. |
| `fakeStorageLifetimeSeconds` | `0` | Average churn lifetime (`0` = never expire). |

### Real ore / storage masking

| Field | Default | Description |
| --- | --- | --- |
| `hideRealOres` | `true` | Hide real ores from client packets (anti-Xray/BlockESP). |
| `hiddenOreTypes` | 19 ore IDs | Real blocks to mask from chunk/block updates. |
| `oreMaskFiller` | `"auto"` | Replacement block ID, or `"auto"` for stone/deepslate/netherrack based on the ore. |
| `hideRealStorage` | `true` | Hide real storage blocks and block entities from client packets. |
| `hiddenStorageTypes` | 52 block IDs | Real container/storage blocks to mask (chests, copper chests, shulkers, barrels, furnaces, hoppers, brewing stands, crafters, shelves, pots, etc.). |
| `storageMaskFiller` | `"auto"` | Replacement block ID, or `"auto"` for dimension/height-based filler. |
| `storageMaskBlockStates` | `true` | Also replace hidden storage block states; `false` only filters block-entity data/updates and leaves containers visible. |
| `visibilityAwareMasking` | `true` | Only mask hidden real blocks that are occluded from the player; visible real blocks stay visible/usable. `false` restores global masking. |
| `visibilityMaxDistance` | `64.0` | Maximum eye-to-block raycast distance for visibility checks (8-256). |
| `visibilityEntityCulling` | `true` | Hide real entities that are occluded from the player's line of sight. |
| `visibilityEntityMaxDistance` | `96.0` | Maximum eye-to-entity raycast distance for entity visibility checks (8-256). |
| `visibilityUpdateIntervalTicks` | `2` | Ticks between visibility raycast sweeps per player (1-40). |
| `visibilityChecksPerTick` | `64` | Hidden block raycast candidates processed per player per sweep (1-4096). |
| `visibilityEntityChecksPerTick` | `32` | Hidden entity raycast candidates processed per player per sweep (1-4096). |

## Commands

`/antiesp status` shows the active configuration, feature flags, total active
decoys and the player/mob/item/block/storage breakdown.

Operator (Fabric permission level 2 / Paper `antiesp.admin`) commands:

- `/antiesp toggle on|off`
- `/antiesp count <0-256>` (player decoys)
- `/antiesp mobs <0-256>`
- `/antiesp items <0-256>`
- `/antiesp blocks <0-256>`
- `/antiesp storage <0-256>`
- `/antiesp radius <1-64>`
- `/antiesp invisible on|off`
- `/antiesp listed on|off`
- `/antiesp feature <players|mobs|items|blocks|storage> <on|off>`
- `/antiesp reload`
- `/antiesp respawn`
- `/antiesp clear` (removes all decoys and restores blocks, then disables the mod until re-enabled)

Changes are saved to the config file.

## Requirements and building (Fabric)

All builds use Fabric Loader `>=0.20.1`. The mod declares Fabric API as a wildcard
dependency; the versions below are the ones used for the build and verification
matrix.

| Minecraft | Jar | Runtime Java | Fabric API | Compat source set |
| --- | --- | --- | --- | --- |
| `1.21.11` | `antiesp-1.0.0+1.21.11.jar` | 21+ | `0.141.7+1.21.11` | `pre-26.2` |
| `26.1`, `26.1.1`, `26.1.2` | `antiesp-1.0.0+<mc>.jar` | 25+ | `0.155.5+26.1.2` | `pre-26.2` |
| `26.2` | `antiesp-1.0.0+26.2.jar` | 25+ | `0.161.2+26.2` | `26.2` |
| `26.3` | `antiesp-1.0.0+26.3.jar` | 25+ | `0.170.0+26.3` | `26.3` |
| `26.4`, `26.4.1` | `antiesp-1.0.0+<mc>.jar` | 25+ | `0.170.1+26.4.1` | `26.4` |

The Gradle build uses Fabric Loom `1.20-SNAPSHOT`, which currently requires Java 25
to run Gradle. Pass `-Pminecraft_version` and `-Pfabric_api_version` to build a
different version; with no properties it builds `1.21.11`:

```bash
JAVA_HOME=/usr/lib/jvm/java-25-openjdk PATH=/usr/lib/jvm/java-25-openjdk/bin:$PATH \
  ./gradlew build
```

Build every supported version:

```bash
for spec in \
  '1.21.11 0.141.7+1.21.11' \
  '26.1 0.155.5+26.1.2' \
  '26.1.1 0.155.5+26.1.2' \
  '26.1.2 0.155.5+26.1.2' \
  '26.2 0.161.2+26.2' \
  '26.3 0.170.0+26.3' \
  '26.4 0.170.1+26.4.1' \
  '26.4.1 0.170.1+26.4.1'; do
  set -- $spec
  ./gradlew build --console=plain \
    -Pminecraft_version="$1" -Pfabric_api_version="$2" || exit 1
done
```

Output jars are `build/libs/antiesp-1.0.0+<minecraft_version>.jar` (plus matching
`-sources.jar` files). Each jar is a regular server-side mod: put the jar matching
your server's Minecraft version in `mods/` together with Fabric API.

## Paper / Leaf plugin (1.21.11)

The Paper plugin lives in `paper-plugin/` and mirrors the Fabric config, commands
and decoy features. It compiles against the local Leaf 1.21.11 server jars with
Java 21 and has no external plugin dependencies.

```bash
cd paper-plugin
JAVA_HOME=/usr/lib/jvm/java-25-openjdk PATH=/usr/lib/jvm/java-25-openjdk/bin:$PATH \
  ../gradlew build -PleafServerDir=/path/to/leaf-1.21.11-server
```

`leafServerDir` (or the `LEAF_SERVER_DIR` environment variable) must point to a
Leaf/Paper 1.21.11 server directory containing `libraries/` and
`versions/1.21.11/leaf-1.21.11.jar`. Output:
`paper-plugin/build/libs/antiesp-paper-1.0.0+1.21.11.jar`. Copy it to the
server's `plugins/` directory and restart; config is written to
`plugins/AntiESP/antiesp.json`.

Note: the Paper plugin resolves `BuiltInRegistries.BLOCK_ENTITY_TYPE` reflectively
by field name because Paper's plugin remapper rewrites its descriptor to `IdMap`
even though the 1.21.11 runtime field is typed `Registry`, which would otherwise
throw `NoSuchFieldError` when spawning storage decoys.

## Verification

The repository was runtime-verified with:

- full Fabric builds and runtime feature tests for `1.21.11`, `26.1`, `26.1.1`,
  `26.1.2`, `26.2`, `26.3`, `26.4`, `26.4.1` — a 49-command suite covering
  every command and all five decoy categories passed with exact chat assertions,
  packet-count checks, config checks and zero server-log errors on every
  version;
- a Paper/Leaf 1.21.11 server with the plugin, running the same 49-command suite
  against a real Fabric client (all 49 chat replies matched, storage `Items` NBT
  observed, no server errors);
- a real 1.21.11 Fabric client running **PlayerESP + Meteor Client** against the
  Leaf server with the default 112 decoys;
- config sanitization/reload tests (malformed JSON, out-of-range clamping, type
  mismatch, partial-config merge) on Fabric 1.21.11 and Paper/Leaf 1.21.11;
- lifetime/resend/restore churn tests (2 s lifetimes, 10-tick resends, clear and
  re-enable) on Fabric 1.21.11, Fabric 26.4.1 and Paper/Leaf 1.21.11;
- default-config smoke tests on all eight Fabric versions, each reaching the
  exact `active=112` status (`48/16/12/24/12`);
- protocol packet capture confirming player/mob/item spawns, block updates,
  block-entity data with loot NBT on full-schema versions, and block restoration
  on clear/disconnect;
- protocol-level ore/storage masking probes on Fabric 1.21.11 and Paper/Leaf
  1.21.11 confirming real ores/storage are replaced in initial chunks, live
  block updates and multi-block updates, real block-entity data is filtered or
  suppressed, and marked decoy packets still arrive with their original states
  and loot NBT;
- visibility-aware live client verification on all eight Fabric versions and
  Paper/Leaf 1.21.11: real ores/storage and storage block entities stay visible
  in line of sight, are masked/hidden when a wall occludes them, reveal again
  when the wall is removed, and re-hide when occluded again; real entities are
  hidden when occluded and restored when visible, while server-side blocks are
  never modified;
- Meteor Client ESP/Tracers/Nametags/StorageESP/Xray/BlockESP verification on all
  eight Fabric versions and Paper/Leaf 1.21.11 with line-of-sight masking,
  including wall occlusion/reveal/re-occlusion and decoy visibility;
- current 152-key config sanitization/reload tests (including the seven
  visibility fields) and 49-command matrix reruns on Fabric 1.21.11 and
  Paper/Leaf 1.21.11 after the player-realism and masking changes.

Note: `playtestmc` captures summarized packet payloads for `26.2`+, so spawn
entity types and storage NBT are decoded and asserted on `1.21.11`/`26.1` and
the Paper/Leaf run; `26.2`–`26.4.1` are verified via exact status chat, packet
counts, config checks and server logs.

See [TESTING.md](TESTING.md) for the exact setup, commands, captured evidence and
per-version results.
