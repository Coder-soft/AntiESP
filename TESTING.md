# Testing AntiESP

AntiESP is verified at three levels:

1. **Expanded decoy suite (players + mobs + items + blocks + storage)** on a
   Paper/Leaf 1.21.11 server with a real Fabric client running PlayerESP and
   Meteor Client, plus protocol packet capture.
2. **Fabric build matrix** for 1.21.11 and every stable 26.x release (`26.1`
   through `26.4.1`) and the Paper plugin build.
3. **Earlier baseline verification** against PlayerESP and the 26.x runtime
   smoke tests.

## 1. Expanded decoy suite verification (1.21.11)

### Test setup

#### Server

- Leaf `1.21.11-179-12f438e` dedicated server on `127.0.0.1:25565`
- AntiESP Paper plugin `antiesp-paper-1.0.0+1.21.11.jar`
- Config: `plugins/AntiESP/antiesp.json`, generated defaults:
  - `enabled=true`
  - players: `decoysPerPlayer=48`, `radius=24.0`, radius bands
    `minRadius=2.5`, `nearRadius=7.0`, `farRadius=15.0`, height `-6..10`,
    side-by-side clusters enabled (`sideBySideChance=0.35`, count `2..5`)
  - mobs: `fakeMobsEnabled=true`, `fakeMobsPerPlayer=16`
  - items: `fakeItemsEnabled=true`, `fakeItemsPerPlayer=12`, buried/enclosed
  - blocks: `fakeBlocksEnabled=true`, `fakeBlocksPerPlayer=24`, buried/enclosed
  - storage: `fakeStorageEnabled=true`, `fakeStoragePerPlayer=12`, loot NBT on
- `online-mode=false`, flat test world

#### Client mods

- Fabric API `0.141.4+1.21.11`
- PlayerESP `1.0-SNAPSHOT` (built from
  [`coder-soft/playeresp`](https://github.com/coder-soft/playeresp))
- Meteor Client `1.21.11-83`

#### Protocol/status check

The stock `playtestmc --bot` packet logger hit a harness-side
`ERR_STREAM_WRITE_AFTER_END` once the 112-decoy stream kept arriving during
shutdown. A small Node `minecraft-protocol` script (`/tmp/opencode/antiesp-bot.mjs`)
joined the same server, waited 2.5 s and ran `/antiesp status`:

```text
[AntiESP] enabled=true count=48 active=112 (you: 112) radius=24.0 invisible=true listed=false features[players=on mobs=on items=on blocks=on storage=on] active[players=48 mobs=16 items=12 blocks=24 storage=12]
```

Server console had no `AntiESP` exceptions and no `NoSuchFieldError` after the
storage fix.

#### Real Fabric client (PlayerESP + Meteor Client)

Run with real rendering under playtestmc/Xvfb:

```bash
playtestmc run \
  --mc 1.21.11 --loader fabric:0.20.1 \
  --mods /tmp/opencode/antiesp-meteor-testmods \
  --server 127.0.0.1:25565 \
  --commands "antiesp status" \
  --join-delay 3000 --command-delay 1000 --stay 5000 \
  --timeout 600 --cpus 0-3 --nice 0 \
  --root /tmp/opencode/pt-antiesp-meteor-render \
  --report /tmp/opencode/pt-antiesp-meteor-render-report.json
```

Result: **`ready`**, joined in 53.5 s, 43,388 packets, 5 issues (all expected
offline-mode auth/Realms/narrator/audio warnings; no AntiESP or client crash):

```text
/antiesp status -> [AntiESP] enabled=true count=48 active=112 (you: 112) radius=24.0 invisible=true listed=false features[players=on mobs=on items=on blocks=on storage=on] active[players=48 mobs=16 items=12 blocks=24 storage=12]
```

Client log confirmed both mods loaded:

```text
[Render thread/INFO]: Initializing Meteor Client
...
- meteor-client 1.21.11-83
- playeresp 1.0-SNAPSHOT
```

Packet capture summary from that run:

```text
43388 total (entity_head_rotation ×18013, sync_entity_position ×15144,
rel_entity_move ×3001, entity_velocity ×2786, entity_move_look ×2132,
entity_metadata ×406, tick_end ×355, spawn_entity ×231, ...)
```

Additional packet categories observed:

- `spawn_entity`: includes 48 player decoys (`type=155` in 1.21.11), plus
  fake mobs and fake items (mixed with existing world entities in the test world).
- `block_change` ×181: fake ore/block and storage overrides plus restoration
  packets as decoys expired, moved out of range, or the client disconnected.
- `tile_entity_data` ×60: fake storage block entities with `id`, `x`, `y`, `z`
  and randomized `Items` NBT, including periodic resends.

An earlier no-render PlayerESP-only run also joined successfully (67.0 s,
19,776 packets) with `block_change` ×72 and `tile_entity_data` ×24. Meteor
Client cannot start under `--no-render` because its font init requires LWJGL;
it started normally with real rendering.

#### Fixes found during testing

- **Mob decoys were 0 active**: in 1.21.11+ `EntityType#getBaseClass()` returns
  `Entity` for every entity type, so the old `LivingEntity`/`Player` base-class
  filter rejected every mob. Both Fabric and Paper now reject `MobCategory.MISC`
  instead, which accepts living mobs while excluding items, arrows, boats, etc.
  Fake mob health metadata is sent for non-MISC types.
- **Paper storage `NoSuchFieldError`**: Paper's plugin remapper rewrote
  `BuiltInRegistries.BLOCK_ENTITY_TYPE`'s descriptor from `Registry` to `IdMap`
  even though the runtime field is `Registry`. The Paper plugin now resolves that
  registry reflectively by field name and invokes `getOptional`/`getKey` through
  reflection, avoiding the baked descriptor.

### Paper plugin build

```bash
cd paper-plugin
JAVA_HOME=/usr/lib/jvm/java-25-openjdk PATH=/usr/lib/jvm/java-25-openjdk/bin:$PATH \
  ../gradlew build --console=plain
```

Result: `BUILD SUCCESSFUL`, output
`paper-plugin/build/libs/antiesp-paper-1.0.0+1.21.11.jar`.

## 2. Fabric build matrix

Every supported version was built after the expanded decoy changes:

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

All 8 builds succeeded, producing `build/libs/antiesp-1.0.0+<mc>.jar` and
matching `-sources.jar` files.

`ItemEntityDataAccessors` was checked against the mapped `ItemEntity` class for
1.21.11 and 26.x: `DATA_ITEM` exists with the expected
`EntityDataAccessor<ItemStack>` type on every version.

## 3. Earlier baseline verification

### PlayerESP verification (1.21.11, baseline defaults)

Before the expanded decoy suite, AntiESP was verified with a real 1.21.11 Fabric
client running PlayerESP and a reflection harness (defaults then:
`decoysPerPlayer=24`, `radius=12.0`). The harness reported:

```text
HARNESS_BEFORE esp=false total=24 remote=24 invisible=24 glowing=0 red=0 healthy=24 listed=1
HARNESS_ENABLE_ESP ok=true now=true
HARNESS_AFTER esp=true total=24 remote=24 invisible=24 glowing=24 red=24 healthy=24 listed=1 PASS=true
HARNESS_DISABLE_ESP ok=true now=false
HARNESS_FINAL_OFF esp=false total=24 remote=24 invisible=24 glowing=0 red=0 healthy=24 listed=1 PASS=true
```

All 24 decoys were client-side `RemotePlayer` instances, invisible, alive, and
became glowing/red only while PlayerESP was enabled.

### 26.x server smoke tests (baseline)

Each version's dedicated Fabric server (Fabric Loader `0.20.1`, matching Fabric
API from the README table) was started with its versioned jar. Every server
logged `AntiESP initialized` and responded to the console commands
`antiesp status`, `toggle off/on`, `count`, and `radius`.

| Minecraft | Server boot + console commands | Client join test (baseline) |
| --- | --- | --- |
| `1.21.11` | PASS | PASS |
| `26.1` | PASS | PASS |
| `26.1.1` | PASS | not run separately (same `pre-26.2` code as 26.1) |
| `26.1.2` | PASS | not run separately (same `pre-26.2` code as 26.1) |
| `26.2` | PASS | PASS |
| `26.3` | PASS | PASS |
| `26.4` | PASS | PASS |
| `26.4.1` | PASS | PASS |

### Compatibility findings fixed during earlier verification

- `26.4` Fabric API `4.0.6` rejects custom lambda command permission predicates.
  `Compat.gamemasterRequirement()` returns `Commands.hasPermission(...)` directly.
- `26.4` requires command argument types to be `SerializableArgument` wrappers.
  `Compat.integerArgument` / `doubleArgument` use `IntegerArgument` /
  `DoubleArgument` on `26.4`.
- `26.4` added a head-rotation field to `ClientboundEntityPositionSyncPacket`.
- `26.3` replaced the swing action in `ClientboundAnimatePacket` with
  `ClientboundSwingAnimationPacket` and introduced `PositionPath`.
- `26.2` moved `EntityType.PLAYER` to `EntityTypes.PLAYER`.

## Raw evidence (local paths from the runs)

- Expanded Paper/Leaf protocol status check: `/tmp/opencode/antiesp-bot.mjs`
- Real client (PlayerESP + Meteor) report:
  `/tmp/opencode/pt-antiesp-meteor-render-report.json`
- Real client (PlayerESP + Meteor) client log:
  `/tmp/opencode/pt-antiesp-meteor-render/instances/1.21.11-fabric-0.20.1/logs/playtest-2026-12-27T08-03-55-115Z.log`
- Real client (PlayerESP + Meteor) packet log:
  `/tmp/opencode/pt-antiesp-meteor-render/instances/1.21.11-fabric-0.20.1/packets.jsonl`
- Real client (PlayerESP only, no-render) report:
  `/tmp/opencode/pt-antiesp-1.21.11-multi-report.json`
- Earlier PlayerESP harness report: `/tmp/opencode/pt-antiesp-5-report.json`
- Earlier 26.x reports: `/tmp/opencode/pt-26.1-report.json`,
  `/tmp/opencode/pt-26.2-report.json`, `/tmp/opencode/pt-26.3-report.json`,
  `/tmp/opencode/pt-render-26.4-report.json`,
  `/tmp/opencode/pt-render-26.4.1-report.json`
- Built Fabric jars: `build/libs/antiesp-1.0.0+<mc>.jar`
- Built Paper jar: `paper-plugin/build/libs/antiesp-paper-1.0.0+1.21.11.jar`
