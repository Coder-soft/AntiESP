# Testing AntiESP

AntiESP is runtime-verified with real Minecraft clients and packet capture across
all eight supported Fabric versions (`1.21.11` and every stable `26.x` release
from `26.1` through `26.4.1`) and the Paper/Leaf 1.21.11 plugin. The suite covers
the full command/config surface, every decoy category, config sanitization and
reload, default 112-decoy operation, and lifetime/resend/restore churn.

Test scripts and captured results live outside the repository in
`/home/codersoft/antiesp-verify/` (paths listed at the end).

## 1. Fabric runtime feature matrix (all 8 versions)

Each version was built from this repository, installed into its own dedicated
Fabric server, and exercised by a real Fabric client (`playtestmc`) running a
49-command suite (`cmds-full.txt`).

### Setup

- Dedicated Fabric server per version: Loader `0.20.1`, flat world, offline
  mode, `network-compression-threshold=-1`, ops entry for `playtest`, no
  monsters/animals/NPCs.
- Server pinned to CPU 3; client pinned to CPUs 0-2.
- Client mods: Fabric API matching the version; on `1.21.11` the test client also
  loads PlayerESP (`1.0-SNAPSHOT`).
- Default config is generated and checked first, then the server is reloaded
  with a reduced-count config (`players=8 mobs=4 items=2 blocks=3 storage=2`,
  `radius=24.0`) so the long client session stays light. This still exercises
  every feature and category.
- `26.4`/`26.4.1` clients run under Xvfb rendering because `playtestmc
  --no-render` crashes with `No supported graphics backend was found`; all other
  versions run with `--no-render`.
- Assertions: exact chat output for all 49 commands, final config file match,
  minimum packet counts for player info / entity spawns / block changes /
  block-entity data, and zero server-log exceptions (`No key layers` flat-world
  noise ignored).

The 49 commands start from the reduced config, change counts to
`10/5/3/4/3` (25 total), test `toggle off/on`, every `feature <name> off/on`
toggle, `radius`, `invisible`, `listed`, `reload`, `respawn`, `clear`, and
`toggle on`, checking the `status` line after each step.

### Results

| Minecraft | Client | Chat | `spawn_entity` | `player_info` | `block_change` | `tile_entity_data` | `entity_destroy` | Config | Server errors | Time |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `1.21.11` | ready | 49/49 | 433 | 244 | 323 | 72 | 415 | match | none | 180.7 s |
| `26.1` | ready | 49/49 | 430 | 244 | 323 | 72 | 412 | match | none | 121.8 s |
| `26.1.1` | ready | 49/49 | 430 | 244 | 325 | 72 | 412 | match | none | 121.1 s |
| `26.1.2` | ready | 49/49 | 431 | 244 | 323 | 72 | 412 | match | none | 121.0 s |
| `26.2` | ready | 49/49 | 428 | 243 | 318 | 70 | 410 | match | none | 165.7 s |
| `26.3` | ready | 49/49 | 428 | 244 | 318 | 70 | 410 | match | none | 172.6 s |
| `26.4` | ready | 49/49 | 430 | 243 | 328 | 72 | 412 | match | none | 128.9 s |
| `26.4.1` | ready | 49/49 | 435 | 243 | 325 | 72 | 413 | match | none | 131.6 s |

All eight versions: `ok=true`.

### Packet-decoding limitation on 26.2+

`playtestmc` derives packet IDs from the version's server jar for 26.2+ and
captures summarized payloads (packet name, size and selected fields). On those
versions the summary does not decode `spawn_entity` entity types or
`tile_entity_data` NBT. Verification for 26.2+ therefore relies on exact status
chat output, packet counts for all five categories, block update counts, config
checks and server-log checks. Full payload checks (spawn types and storage
`Items` NBT) were performed on the full-schema versions `1.21.11` and `26.1`
(`be_items=true`, `be_id=true`), and on the Paper/Leaf 1.21.11 run below.

### Compatibility fixes verified by the matrix

- `26.4` Fabric API `4.0.6` rejects custom lambda command permission predicates;
  `Compat.gamemasterRequirement()` returns `Commands.hasPermission(...)` directly.
- `26.4` requires command argument types to be `SerializableArgument` wrappers;
  `Compat.integerArgument` / `doubleArgument` use `IntegerArgument` /
  `DoubleArgument` on `26.4`.
- `26.4` added a head-rotation field to `ClientboundEntityPositionSyncPacket`.
- `26.3` replaced the swing action in `ClientboundAnimatePacket` with
  `ClientboundSwingAnimationPacket` and introduced `PositionPath`.
- `26.2` moved `EntityType.PLAYER` to `EntityTypes.PLAYER`.

## 2. Paper / Leaf 1.21.11 full feature suite

### Setup

- Leaf `1.21.11-179-12f438e` dedicated server on `127.0.0.1:25565`.
- AntiESP Paper plugin `antiesp-paper-1.0.0+1.21.11.jar` in `plugins/`.
- Fresh world player state: the test player's `playerdata` is reset before the
  run (a previous death can otherwise leave `Health: 0` and make Leaf reject
  commands from the removed player).
- Deterministic safe spawn: `gamerule respawn_radius 0` and
  `setworldspawn -9 66 28` before the client connects (1.21.11 uses snake_case
  gamerule names; the spawn radius gamerule is `respawn_radius`). The player
  then spawns at `(-8.5, 66.0, 28.5)` on solid ground with enclosed blocks for
  buried item decoys.
- Default config is generated and verified (`152` keys, including the 7 masking,
  7 visibility and 9 player-realism fields), then reloaded with the same reduced
  `8/4/2/3/2` config before the
  client joins. The isolated rerun used port `25570` with `difficulty=peaceful`
  and hostile mob spawning disabled so accumulated test-world zombies cannot
  kill the client mid-suite.
- Real 1.21.11 Fabric client (`playtestmc --no-render`) runs the same 49-command
  suite with packet capture.

### Results

`ok=true`, `client_outcome=ready`, `process_ms=238810` (isolated rerun after
the masking changes):

- Chat: **49/49 exact match**.
- `default_config_match=true`, `default_config_keys=152`,
  `reload_before_client=true`, `config_match=true`.
- Packets: total `87140`, `spawn_entity=650`, `player_info=242`,
  `block_change=349`, `tile_entity_data=78`, `entity_destroy=553`.
- Storage payload: `be_items=true`, `be_id=true` (randomized `Items` NBT and
  `minecraft:*` block-entity IDs observed).
- Server log: no AntiESP exceptions or fatal lines.

### Real rendering client (PlayerESP + Meteor Client)

An earlier run with real rendering under playtestmc/Xvfb against the Leaf server
with the **default 112 decoys** (`48/16/12/24/12`) joined in 53.5 s with
`43,388` packets and no AntiESP or client crash. Both mods loaded:

```text
[Render thread/INFO]: Initializing Meteor Client
...
- meteor-client 1.21.11-83
- playeresp 1.0-SNAPSHOT
```

`/antiesp status` returned:

```text
[AntiESP] enabled=true count=48 active=112 (you: 112) radius=24.0 invisible=true listed=false features[players=on mobs=on items=on blocks=on storage=on] active[players=48 mobs=16 items=12 blocks=24 storage=12]
```

Packet capture showed player/mob/item spawns, `block_change` overrides and
restorations, and `tile_entity_data` with `id`, coordinates and randomized
`Items` NBT including periodic resends.

### Fixes found during Paper/Leaf testing

- **Mob decoys were 0 active**: in 1.21.11+ `EntityType#getBaseClass()` returns
  `Entity` for every entity type, so the old `LivingEntity`/`Player` base-class
  filter rejected every mob. Both Fabric and Paper now reject `MobCategory.MISC`
  instead, accepting living mobs while excluding items, arrows, boats, etc.
- **Paper storage `NoSuchFieldError`**: Paper's plugin remapper rewrote
  `BuiltInRegistries.BLOCK_ENTITY_TYPE`'s descriptor from `Registry` to `IdMap`
  even though the runtime field is `Registry`. The Paper plugin resolves that
  registry reflectively by field name and invokes `getOptional`/`getKey` through
  reflection.
- **Partial-config reload produced null defaults**: Gson deserializes a partial
  JSON without running Java field initializers, leaving absent keys null/zero.
  `AntiEspConfig` now has an explicit no-arg constructor so field defaults are
  applied before sanitization and save-back.

## 3. Config sanitization and reload tests

Run on Fabric `1.21.11` and Paper/Leaf `1.21.11` with console-only servers (no
client join). Both targets passed every step:

1. **Malformed JSON at startup** (`{ this is not valid json`): warning logged,
   server starts, config rewritten with all default values (including default
   name suffixes).
2. **Out-of-range config + `/antiesp reload`**: all invalid values clamped to
   safe bounds (e.g. `decoysPerPlayer=256`, `radius=64.0`, `minRadius=50.0`,
   `fakeStoragePerPlayer=0`, list entries trimmed/filtered, empty fallback lists
   restored), sanitized file written back, server stays alive.
3. **Status after clamping**: reports `count=256`, `radius=64.0`, `active=0`,
   all five features on.
4. **Type-mismatch JSON** (`{"radius": "big", "decoysPerPlayer": "lots"}`) +
   reload: warning logged, defaults restored, no crash.
5. **Partial config** + reload: supplied keys applied (`radius=30.0`,
   `fakeMobsPerPlayer=5`, `fakeItemsPerPlayer=0`, `fakeBlocksEnabled=false`,
   `mobResendTicks=40`, `decoyLifetimeSeconds=7`), unspecified keys remain at
   defaults (`decoysPerPlayer=48`, `fakeBlocksPerPlayer=24`,
   `fakeStoragePerPlayer=12`, `fakeMobsEnabled=true`), config has `152` keys.
6. **No fatal lines** (`NoSuchFieldError`, `NoClassDefFoundError`, `FATAL`, etc.).

Result: `fabric-1.21.11` PASS, `paper-leaf-1.21.11` PASS.

## 4. Lifetime / resend / churn tests

Tests decoy expiration and replacement, periodic resend refreshes, block
restoration, and clear/toggle behavior.

- Config: `6/3/2/2/2` decoys, all lifetimes `2` s, all resend intervals `10`
  ticks, spawn batches `64`, `sideBySideChance=0.0`, `radius=20.0`.
- Commands: `status` ×4, `clear`, `status`, `toggle on`, `status`.
- Expected exact chat:
  - four status lines with `active=15 (you: 15)` and
    `active[players=6 mobs=3 items=2 blocks=2 storage=2]`;
  - `[AntiESP] cleared 15 decoys (disabled until re-enabled)`;
  - `status` with `enabled=false active=0`;
  - `[AntiESP] enabled`;
  - `status` with `enabled=true active=15`.
- Packet assertions: `spawn_entity >= 150`, `entity_destroy >= 80`,
  `block_change >= 150`, `tile_entity_data >= 50`, `player_info >= 40`, and
  storage payload checks on full-schema versions.
- Targets: Fabric `1.21.11`, Fabric `26.4.1`, Paper/Leaf `1.21.11`.

All three targets passed (`ok=true`, `chat_match=true`, `config_match=true`,
zero server-log errors):

| Target | `spawn_entity` | `entity_destroy` | `player_info` | `block_change` | `tile_entity_data` | Storage NBT |
| --- | --- | --- | --- | --- | --- | --- |
| Fabric `1.21.11` | 431 | 419 | 99 | 321 | 133 | `be_items=true`, `be_id=true` |
| Fabric `26.4.1` | 429 | 414 | 96 | 318 | 129 | not decoded (summarized packets) |
| Paper/Leaf `1.21.11` | 464 | 373 | 87 | 296 | 119 | `be_items=true`, `be_id=true` |

The high `spawn_entity`/`entity_destroy`/`block_change`/`tile_entity_data`
counts confirm decoys repeatedly expired, respawned, resent updates and restored
their block overrides, and `clear` restored the world and disabled the mod.

## 5. Defaults smoke tests (112 decoys, all 8 Fabric versions)

Verifies the generated default config values and that the default
`48/16/12/24/12` configuration actually reaches `active=112` on every version.

- Each version: fresh default config generated, key defaults checked, client
  joins, runs `antiesp status`.
- Expected exact status:

```text
[AntiESP] enabled=true count=48 active=112 (you: 112) radius=24.0 invisible=true listed=false features[players=on mobs=on items=on blocks=on storage=on] active[players=48 mobs=16 items=12 blocks=24 storage=12]
```

- Packet minimums: `spawn_entity >= 76` (48 players + 16 mobs + 12 items),
  `player_info >= 48`, `block_change >= 36` (24 blocks + 12 storage),
  `tile_entity_data >= 12`.
- `26.4`/`26.4.1` run under Xvfb rendering; others use `--no-render`.

All eight versions passed (`ok=true`, `chat_match=true`,
`default_config_match=true`, zero server-log errors). Those baseline runs were
captured with the earlier `121`-key config; the 7 masking, 7 visibility and 9
player-realism fields were added later and are checked as `152` keys in the
post-masking config, mcmcp and matrix reruns below:

| Minecraft | Client | `spawn_entity` | `player_info` | `block_change` | `tile_entity_data` | `entity_destroy` | Storage NBT | Time |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `1.21.11` | ready | 89 | 50 | 72 | 24 | 12 | `be_items=true`, `be_id=true` | 43.9 s |
| `26.1` | ready | 88 | 50 | 72 | 24 | 12 | `be_items=true`, `be_id=true` | 32.6 s |
| `26.1.1` | ready | 88 | 50 | 72 | 24 | 12 | `be_items=true`, `be_id=true` | 35.0 s |
| `26.1.2` | ready | 89 | 50 | 72 | 24 | 12 | `be_items=true`, `be_id=true` | 33.9 s |
| `26.2` | ready | 88 | 50 | 72 | 24 | 12 | not decoded | 32.2 s |
| `26.3` | ready | 88 | 50 | 72 | 24 | 12 | not decoded | 35.0 s |
| `26.4` | ready | 88 | 50 | 72 | 24 | 12 | not decoded | 40.6 s |
| `26.4.1` | ready | 92 | 50 | 72 | 24 | 12 | not decoded | 38.4 s |

Every version reached the exact default status line with all 112 decoys active
(`48/16/12/24/12`) and confirmed the generated default config values.

## 6. Builds

Fabric builds for all 8 versions succeeded:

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
  JAVA_HOME=/usr/lib/jvm/java-25-openjdk PATH=/usr/lib/jvm/java-25-openjdk/bin:$PATH \
    ./gradlew build --console=plain \
    -Pminecraft_version="$1" -Pfabric_api_version="$2" || exit 1
done
```

Output: `build/libs/antiesp-1.0.0+<mc>.jar` and matching `-sources.jar`.

Paper plugin build:

```bash
cd paper-plugin
JAVA_HOME=/usr/lib/jvm/java-25-openjdk PATH=/usr/lib/jvm/java-25-openjdk/bin:$PATH \
  ../gradlew build --console=plain \
  -PleafServerDir=/home/codersoft/.mayowey/servers/leaf-1.21.11
```

Result: `BUILD SUCCESSFUL`, output
`paper-plugin/build/libs/antiesp-paper-1.0.0+1.21.11.jar`. `leafServerDir` can
also be supplied via the `LEAF_SERVER_DIR` environment variable.

## 7. Real ore / storage masking verification

### Global mask probes (pre-visibility)

After adding packet masking, the protocol-level masking path was verified with a
purpose-built protocol bot (`mask-bot.mjs`) on isolated servers (Fabric 1.21.11
on port `25630`, Leaf 1.21.11 on port `25570`) while a real client was not
connected. The probe placed real ores/storage blocks, connected the bot to
capture initial chunks and live updates, then issued live `setblock` and
`data merge block` commands next to the bot.

### Fabric 1.21.11 (`srv-1.21.11`)

- Initial chunk `(0,0)` real blocks placed at `(2,-50,2) diamond_ore`,
  `(3,-50,2) deepslate_diamond_ore`, `(4,-50,2) ancient_debris`,
  `(2,-50,4) chest`, `(3,-50,4) barrel`, `(4,-50,4) shulker_box`,
  `(5,-50,4) furnace` all decoded as fillers: `stone`, `deepslate`,
  `netherrack`, and `deepslate` for the four containers. No hidden ore/storage
  block states were found anywhere in the chunk and `blockEntities` was `[]`.
- Live `setblock` updates near the bot arrived masked: `diamond_ore -> stone`,
  `deepslate_diamond_ore -> deepslate`, `ancient_debris -> netherrack`,
  `chest/barrel/shulker_box -> deepslate`.
- `data merge block` on a real chest produced no `tile_entity_data` packet and
  only a masked `block_change` (`deepslate`).
- Marked decoy packets passed unchanged: fake `coal_ore`, `redstone_ore`,
  `lapis_ore`, `deepslate_coal_ore`, `smoker`, `chest`, `shulker_box`
  `block_change` packets arrived with their real ore/storage states, and decoy
  `tile_entity_data` arrived with loot `Items` NBT.
- Server log had zero masking warnings/errors after the Mixin accessor fix.

### Paper / Leaf 1.21.11 (`leaf-test`, flat `maskworld`)

- The probe captured `213` `map_chunk` packets, all decoded without error;
  scanning every block state in every chunk found **zero** hidden ore/storage
  states. Chunk `(0,0)` real blocks at `(2,-50,2)`, `(3,-50,2)`, `(4,-50,2)`,
  `(2,-50,4)`, `(3,-50,4)`, `(4,-50,4)`, `(5,-50,4)` decoded to the same
  fillers (`stone`, `deepslate`, `netherrack`, `deepslate`), and every chunk had
  an empty `blockEntities` list (real storage block entities filtered).
- Live real `setblock` commands produced masked `block_change` packets:
  `diamond_ore -> stone`, `deepslate_diamond_ore -> deepslate`,
  `ancient_debris -> netherrack`, `chest/barrel/shulker_box -> deepslate`.
- Real `data merge block` on the live chest produced no `tile_entity_data` for
  that position; the 20 observed `tile_entity_data` packets were all marked
  storage decoys (`ender_chest`, `dispenser`, `smoker`) carrying randomized
  `Items` NBT.
- The 47 `block_change` packets were all decoy ore/storage states plus the 6
  masked live real updates; marked decoy packets were not altered.
- Server log had zero masking warnings/errors.

### Matrix and config reruns after masking

- Fabric `1.21.11`: `ok=true`, 49/49 exact chat, `152` config keys, all packet
  minimums met, zero server-log errors.
- Paper/Leaf `1.21.11` (isolated `leaf-test`): `ok=true`, 49/49 exact chat,
  `152` config keys, zero server-log errors.
- Config sanitization/reload suite on both targets: PASS with `152` keys.
- All 8 Fabric jars were rebuilt after the accessor-mixin changes and the Paper
  jar was rebuilt; additional 26.x matrix reruns are recorded in
  `matrix-results.json`.

### Visibility-aware masking (line-of-sight, live clients)

The default `visibilityAwareMasking=true` and `visibilityEntityCulling=true`
behavior was verified with real clients on all eight CI-built Fabric jars and
the rebuilt Paper/Leaf 1.21.11 jar. Both harnesses pin the player to a
deterministic spot and re-teleport before each geometry stage; the mcmcp harness
also records the positions in `pos_log`. The client can still drift ~0.5–1
block between teleports (the initial `26.3` mcmcp run drifted around the wall
corner and failed 11 occlusion checks; the rerun with pinning passed all
checks). The first `1.21.11` Meteor run drifted far enough around the 3-wide
wall's south edge that the chest was legitimately visible around the corner
while the ore stayed occluded; both harnesses now use a 9-block-wide wall
(`pz-4..pz+4`), and the `1.21.11` Meteor rerun passed all checks.

**Live mcmcp client suite:** each run checks that a real diamond ore, chest block
state and chest block entity in open line of sight stay visible (real block and
block-entity data delivered) while the server keeps the real blocks; a 4-block
stone wall between the player and the targets masks the ore/storage and removes
the block entity; breaking the wall reveals all three; rebuilding the wall
re-hides them while AntiESP remains enabled; a real armor stand in line of sight
stays visible, an occluded one is hidden, wall break reveals it and re-occlusion
hides it; decoy players/mobs/items/ore/storage remain visible; tab-list default
stays unlisted with working `listed` toggle; `invisible` restores; and the
server/client logs stay clean.

| Target | Server | Boolean checks | Config keys |
| --- | --- | --- | --- |
| `1.21.11` | Fabric (CI jar) | 47/47 | 152 |
| `26.1` | Fabric (CI jar) | 47/47 | 152 |
| `26.1.1` | Fabric (CI jar) | 47/47 | 152 |
| `26.1.2` | Fabric (CI jar) | 47/47 | 152 |
| `26.2` | Fabric (CI jar) | 47/47 | 152 |
| `26.3` | Fabric (CI jar) | 47/47 | 152 |
| `26.4` | Fabric (CI jar) | 47/47 | 152 |
| `26.4.1` | Fabric (CI jar) | 47/47 | 152 |
| `1.21.11` | Paper/Leaf (external shared server) | 48/48 | 152 |

The external Leaf run includes `external_skybox_decoys_ready` in addition to
the 47 Fabric checks. Every target also has `default_config_keys=152`.

**Live Meteor Client suite:** each run drives Meteor's own ESP, Tracers,
Nametags, StorageESP, Xray and BlockESP modules through chat commands and
checks decoy visibility, real block/block-entity visibility in line of sight,
wall occlusion, wall-break reveal and re-occlusion, toggling AntiESP off/on
with chunk reload, and clean server/client logs. All targets have
`default_config_keys_ok=true` (152 keys).

| Target | Server | Boolean checks |
| --- | --- | --- |
| `1.21.11` | Fabric (CI jar) | 51/51 |
| `26.1` | Fabric (CI jar) | 51/51 |
| `26.1.1` | Fabric (CI jar) | 51/51 |
| `26.1.2` | Fabric (CI jar) | 51/51 |
| `26.2` | Fabric (CI jar) | 51/51 |
| `26.3` | Fabric (CI jar) | 51/51 |
| `26.4` | Fabric (CI jar) | 51/51 |
| `26.4.1` | Fabric (CI jar) | 51/51 |
| `1.21.11` | Paper/Leaf (external shared server) | 52/52 |

The external Leaf Meteor run includes `external_skybox_decoys_ready` in
addition to the 51 Fabric checks.

**Post-visibility config and Leaf 49-command reruns:**

- Config sanitization/reload suite: PASS on Fabric `1.21.11` and Paper/Leaf
  `1.21.11` with `152` keys and the seven visibility defaults/clamps.
- Paper/Leaf 49-command suite: `ok=true`, 49/49 exact chat,
  `default_config_match=true`, `default_config_keys=152`,
  `reload_before_client=true`, `config_match=true`, `be_items=true`,
  `be_id=true`, zero server-log errors. Packet totals: total `33298`,
  `spawn_entity=561`, `player_info=243`, `block_change=349`,
  `tile_entity_data=82`, `entity_destroy=521`.

### Mob decoy realism

Live protocol capture on the Leaf server with the rebuilt Paper jar confirmed the
mob changes:

- No decoy spawns used `spider` or `enderman` (nor any other eye-layer mob that
  renders while invisible). Default `mobTypes` now has 25 IDs and legacy 23-ID
  configs migrate automatically.
- Decoy mobs spawned around the viewer, snapped to ground where possible, and
  wandered with waypoint/pause updates instead of orbiting or staring at the
  viewer.
- Nether-only mobs (`piglin`, `hoglin`, `blaze`, `zombified_piglin`, etc.) are
  excluded from Overworld decoy selection and only used in the Nether, with a
  fallback to the configured list if no dimension-compatible mobs are available.
- Config sanitization/reload suite passed on Fabric `1.21.11` and Paper/Leaf
  `1.21.11` with `152` keys and the new player-realism, wander, ground-snap and
  visibility clamps.
- All eight Fabric version jars and the Paper `1.21.11` jar built successfully.

### Player decoy realism

Player decoys now send the full vanilla-style spawn sequence and movement
profile instead of a bare invisible orbit:

- Signed Mojang skin textures (`skinTextures`, 10 built-in `value|signature`
  entries) are attached to the fake `GameProfile`; `INITIALIZE_CHAT` is included
  in the player-info update.
- `ClientboundUpdateAttributesPacket` is sent after metadata with the vanilla
  player attribute set and configured `playerHealth`.
- With `playerWander=true` (default), decoys walk between ground-snapped
  waypoints using compact `PosRot`/`Rot` packets and periodic full position
  syncs, with correct `onGround`, separate body/head yaw, pauses and idle
  look-around. `playerWander=false` keeps the legacy viewer-orbit movement.
- Out-of-range player decoys despawn and respawn using `playerDespawnMargin`.
- Config sanitization/reload coverage now checks `152` keys and the new
  `playerWanderSpeed`, `playerWanderRadius`, `playerPauseChance`,
  `playerPauseMinTicks`, `playerPauseMaxTicks`, `playerDespawnMargin`,
  `skinTextures` and the seven visibility defaults/clamps.

## 8. Earlier baseline verification

### PlayerESP reflection harness (1.21.11)

Before the expanded decoy suite, AntiESP was verified with a real 1.21.11 Fabric
client running PlayerESP and a reflection harness (defaults then:
`decoysPerPlayer=24`, `radius=12.0`):

```text
HARNESS_BEFORE esp=false total=24 remote=24 invisible=24 glowing=0 red=0 healthy=24 listed=1
HARNESS_ENABLE_ESP ok=true now=true
HARNESS_AFTER esp=true total=24 remote=24 invisible=24 glowing=24 red=24 healthy=24 listed=1 PASS=true
HARNESS_DISABLE_ESP ok=true now=false
HARNESS_FINAL_OFF esp=false total=24 remote=24 invisible=24 glowing=0 red=0 healthy=24 listed=1 PASS=true
```

All 24 decoys were client-side `RemotePlayer` instances, invisible, alive, and
became glowing/red only while PlayerESP was enabled.

### Stationary player-decoy variance (Paper/Leaf 1.21.11)

Verified on the rebuilt Paper jar with the then-current default config (`121`
keys before the 7 masking fields and 9 player-realism fields were added;
current default is `152`),
`stationaryChance=0.35`, `stationaryDriftRadius=0.75`. A real 1.21.11 Fabric
client joined the live Leaf server for 22 s and its captured packets were
analyzed per player-decoy entity:

- `49` player-decoy spawns tracked (`type=155`).
- `23` stayed within a `1.16`-block extent of their spawn point (most within
  `0.2-0.95` blocks), confirming the stationary branch.
- `26` moved normally, with movement extents from `7.22` to `42.18` blocks
  (median `30.08`).
- Config sanitization via `antiesp reload`: `stationaryChance=5.0` clamped to
  `1.0`, `stationaryDriftRadius=-3.0` clamped to `0.0`.

Raw evidence: `/home/codersoft/antiesp-verify/report-stationary.json` and
`/home/codersoft/antiesp-verify/pt-stationary/`.

The rebuilt Fabric `1.21.11` jar was also re-run through the full 49-command
matrix suite: `49/49` exact chat, `ok=true`, zero server-log errors. All eight
Fabric version jars compiled successfully after the change.

### Earlier 26.x server smoke tests

Each version's dedicated Fabric server started with its versioned jar, logged
`AntiESP initialized`, and answered console `status`, `toggle off/on`, `count`
and `radius` commands. Client join smoke tests passed for `1.21.11`, `26.1`,
`26.2`, `26.3`, `26.4` and `26.4.1`; `26.1.1`/`26.1.2` share the pre-26.2 code
path and were covered by the full runtime matrix above.

## Raw evidence (local paths from the runs)

- Runtime matrix orchestrator: `/home/codersoft/antiesp-verify/run-matrix.py`
- Runtime matrix results: `/home/codersoft/antiesp-verify/matrix-results.json`
- Full command suite: `/home/codersoft/antiesp-verify/cmds-full.txt`
- Per-version client reports: `/home/codersoft/antiesp-verify/report-<mc>.json`
- Per-version packet logs:
  `/home/codersoft/antiesp-verify/pt-<mc>/instances/<mc>-fabric-0.20.1/packets.jsonl`
- Paper/Leaf full feature test: `/home/codersoft/antiesp-verify/run-leaf.py`,
  results `/home/codersoft/antiesp-verify/leaf-result.json`,
  report `/home/codersoft/antiesp-verify/report-leaf.json`
- Config tests: `/home/codersoft/antiesp-verify/run-config-tests.py`,
  results `/home/codersoft/antiesp-verify/config-test-results.json`
- Churn tests: `/home/codersoft/antiesp-verify/run-churn.py`,
  results `/home/codersoft/antiesp-verify/churn-results.json`
- Defaults smoke tests: `/home/codersoft/antiesp-verify/run-defaults-smoke.py`,
  results `/home/codersoft/antiesp-verify/defaults-results.json`
- Stationary-decoy packet capture: `/home/codersoft/antiesp-verify/pt-stationary/`,
  report `/home/codersoft/antiesp-verify/report-stationary.json`
- Masking protocol bot: `/home/codersoft/antiesp-verify/mask-bot.mjs`
- Masking probes: `/tmp/opencode/probe-mask.py` (Fabric) and
  `/tmp/opencode/probe-paper.py` (Paper/Leaf isolated)
- Isolated Paper/Leaf matrix rerun: `/home/codersoft/antiesp-verify/leaf-isolated-result.json`
  and `/home/codersoft/antiesp-verify/report-leaf-isolated.json`
- Visibility-aware live-client harnesses: `/home/codersoft/antiesp-verify/mcmcp-harness.py`
  and `/home/codersoft/antiesp-verify/meteor-harness.py`; results under
  `/home/codersoft/antiesp-verify/mcmcp-results/vis2-mcmcp-*` and
  `/home/codersoft/antiesp-verify/mcmcp-results/vis2-meteor-*`
- Visibility-aware Meteor matrix summary:
  `/home/codersoft/antiesp-verify/meteor-vis2-summary.json`
- CI-built Fabric jars used for the visibility runs:
  `/home/codersoft/antiesp-verify/ci-artifacts/Artifacts-<mc>/`
- Built Fabric jars: `build/libs/antiesp-1.0.0+<mc>.jar`
- Built Paper jar: `paper-plugin/build/libs/antiesp-paper-1.0.0+1.21.11.jar`
