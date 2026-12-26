# Testing AntiESP

AntiESP has two layers of verification:

1. **Behaviour against PlayerESP** on Minecraft 1.21.11 (real client, real
   PlayerESP mod, reflection harness).
2. **Multi-version build, server and join verification** for 1.21.11 and every
   stable 26.x release (`26.1` through `26.4.1`).

## 1. PlayerESP verification (Minecraft 1.21.11)

AntiESP was verified in a real Minecraft **1.21.11** client against
[`coder-soft/playeresp`](https://github.com/coder-soft/playeresp).

### Test setup

#### Server

- Minecraft `1.21.11` dedicated server, Fabric Loader `0.20.1`
- Fabric API `0.141.7+1.21.11`
- AntiESP `antiesp-1.0.0+1.21.11.jar`, default `config/antiesp.json`
  (`enabled=true`, `decoysPerPlayer=24`, `radius=12.0`, `invisible=true`,
  `listed=false`)
- `online-mode=false`, port `25575`, flat world, `playtest` opped at level 4

#### Client mods

- Fabric API `0.141.7+1.21.11`
- PlayerESP `1.0-SNAPSHOT` (built from the source repository above)
- A client-only test harness (`antiesp-harness 1.0.0`, kept outside the mod's
  production sources) that:
  1. waits 120 client ticks after joining, logs player counts and takes a
     baseline screenshot;
  2. sets PlayerESP's `PlayerespClient.espEnabled` field to `true` through
     reflection, waits 40 ticks, logs the result and requests a screenshot;
  3. disables ESP again, waits 20 ticks, and logs whether the glow/color
     returned to normal.

For every non-local `AbstractClientPlayer` it counts: total players,
`RemotePlayer` instances, `isInvisible()`, `isCurrentlyGlowing()`,
`getTeamColor() == 0xFF0000`, and `getHealth() > 0`, plus the number of listed
tab-list players.

#### Launch

```bash
playtestmc run \
  --mc 1.21.11 --loader fabric:0.20.1 \
  --mods /tmp/opencode/antiesp-testmods \
  --server 127.0.0.1:25575 \
  --commands "antiesp status" \
  --join-delay 3000 --command-delay 1000 --stay 60000 \
  --timeout 1200 --cpus 0-3 --nice 0 \
  --no-render \
  --root /tmp/opencode/pt-antiesp-1 \
  --report /tmp/opencode/pt-antiesp-5-report.json
```

`--no-render` keeps the real Minecraft client, Fabric loader and mods, but
stubs out LWJGL rendering. It was used for the recorded passing run because
software rendering under heavy host CPU load delayed client chunk loading past
the server's keep-alive timeout. The client-side entity list, PlayerESP mixins
and harness checks all ran normally.

### Results

Report outcome: **`ready`** — joined `127.0.0.1:25575` in 273.9 s, ran
`/antiesp status`, logged 42,793 packets, and exited cleanly after the stay.

Command response:

```text
[AntiESP] enabled=true count=24 active=24 (you: 24) radius=12.0 invisible=true listed=false
```

Client log (`HARNESS_*` lines):

```text
HARNESS_BEFORE esp=false total=24 remote=24 invisible=24 glowing=0 red=0 healthy=24 listed=1
HARNESS_ENABLE_ESP ok=true now=true
HARNESS_AFTER esp=true total=24 remote=24 invisible=24 glowing=24 red=24 healthy=24 listed=1 PASS=true
HARNESS_DISABLE_ESP ok=true now=false
HARNESS_FINAL_OFF esp=false total=24 remote=24 invisible=24 glowing=0 red=0 healthy=24 listed=1 PASS=true
```

What this shows:

- All 24 decoys are client-side `RemotePlayer` instances, invisible, and have
  health `20` (alive).
- With PlayerESP disabled, none are glowing or red.
- With PlayerESP enabled, all 24 are reported as glowing (`isCurrentlyGlowing`
  mixin) and have team color `0xFF0000` (`getTeamColor` mixin), confirming the
  decoys pass PlayerESP's checks and enter its outline path.
- With PlayerESP disabled again, all glow and red color disappear.
- `listed=1` is the local player only, so `listed=false` keeps decoys out of
  the tab list.

Packet capture summary for the run:

```text
42793 total: sync_entity_position ×20196, entity_head_rotation ×20196,
tick_end ×1470, animation ×289, entity_metadata ×250, update_time ×85,
position ×73, map_chunk ×49, ... player_info / spawn_entity for the 24 decoys
```

The full per-packet capture also contains the initial `player_info` updates,
`add_entity` (`spawn_entity`) packets for 24 player entities, metadata updates
with invisibility, and periodic movement/head-rotation streams.

Server console command checks after the client run:

```text
> antiesp status
[AntiESP] enabled=true count=24 active=0 radius=12.0 invisible=true listed=false
> antiesp toggle off
[AntiESP] disabled
> antiesp status
[AntiESP] enabled=false count=24 active=0 radius=12.0 invisible=true listed=false
> antiesp toggle on
[AntiESP] enabled
> antiesp status
[AntiESP] enabled=true count=24 active=0 radius=12.0 invisible=true listed=false
```

## 2. Multi-version verification (1.21.11 + all 26.x)

### Build matrix

Every supported version was built with the compatibility source set selected
by `build.gradle`:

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

All 8 builds succeeded, producing `build/libs/antiesp-1.0.0+<mc>.jar` (plus
matching `-sources.jar` files).

### Server smoke tests

Each version's dedicated Fabric server (Fabric Loader `0.20.1`, matching Fabric
API from the table above) was started with its versioned jar. Every server
logged `AntiESP initialized` and responded correctly to the console commands:

```text
antiesp status
antiesp toggle off
antiesp status
antiesp toggle on
antiesp count 4
antiesp radius 8
antiesp status
antiesp count 24
antiesp radius 12
antiesp status
```

| Minecraft | Jar | Server boot + console commands | Client join test |
| --- | --- | --- | --- |
| `1.21.11` | `antiesp-1.0.0+1.21.11.jar` | PASS | PASS (rebuilt jar) |
| `26.1` | `antiesp-1.0.0+26.1.jar` | PASS | PASS |
| `26.1.1` | `antiesp-1.0.0+26.1.1.jar` | PASS | not run separately (same `pre-26.2` code as 26.1) |
| `26.1.2` | `antiesp-1.0.0+26.1.2.jar` | PASS | not run separately (same `pre-26.2` code as 26.1) |
| `26.2` | `antiesp-1.0.0+26.2.jar` | PASS | PASS |
| `26.3` | `antiesp-1.0.0+26.3.jar` | PASS | PASS |
| `26.4` | `antiesp-1.0.0+26.4.jar` | PASS | PASS |
| `26.4.1` | `antiesp-1.0.0+26.4.1.jar` | PASS | PASS |

The rebuilt `1.21.11` jar was also re-verified at runtime against a real client
(no PlayerESP mod loaded): it joined, reported `active=24`, streamed decoy
position/head/arm packets, and passed the console toggle checks.

### Client join results

A real Fabric client (Fabric Loader `0.20.1`, no client mods needed) joined each
server, ran `/antiesp status`, and stayed connected long enough to exercise
decoy spawning, movement, head rotation and arm swings.

| Minecraft | Join time | `/antiesp status` | Decoy packet evidence (clientbound) |
| --- | --- | --- | --- |
| `1.21.11` | 75.6 s | `active=24 (you: 24)` | 17,167 packets: `sync_entity_position` ×8088, `entity_head_rotation` ×8088, `animation` ×121, `entity_metadata` ×109, `spawn_entity` ×24 |
| `26.1` | 73.4 s | `active=24 (you: 24)` | 20,346 packets: `sync_entity_position` ×8778, `entity_head_rotation` ×8650, `animation` ×117, `entity_metadata` ×143, `spawn_entity` ×47 |
| `26.2` | 60.5 s | `active=24 (you: 24)` | 14,219 packets: `entity_position_sync` ×6446, `rotate_head` ×6443, `animate` ×96, `set_entity_data` ×98 |
| `26.3` | 66.8 s | `active=24 (you: 24)` | 13,838 packets: `rotate_head` ×6419, `entity_position_sync` ×6398, `swing_animation` ×95, `set_entity_data` ×94 |
| `26.4` | 67.4 s | `active=24 (you: 24)` | 16,824 packets: `rotate_head` ×6689, `entity_position_sync` ×6685, `swing_animation` ×96, `set_entity_data` ×141 |
| `26.4.1` | 137.7 s | `active=24 (you: 24)` | 15,804 packets: `rotate_head` ×6302, `entity_position_sync` ×6277, `swing_animation` ×90, `set_entity_data` ×142 |

Every join run also verified server console toggling after the client left:
`antiesp toggle off` → `enabled=false ... active=0`, then `antiesp toggle on` →
`enabled=true ... active=0`.

The `26.4`/`26.4.1` clients require real graphics backend initialization even
for a headless run, so those two were launched with software Vulkan/OpenGL under
Xvfb/Wayland. The only logged client errors were expected offline-mode
auth/Realms/narrator/audio warnings; the game joined and rendered normally.

### Compatibility findings fixed during verification

- `26.4` Fabric API `4.0.6` rejects custom lambda command permission predicates.
  `Compat.gamemasterRequirement()` now returns `Commands.hasPermission(...)`
  directly (`PermissionProviderCheck`).
- `26.4` requires command argument types to be `SerializableArgument` wrappers.
  `Compat.integerArgument` / `doubleArgument` and their getters use
  `IntegerArgument` / `DoubleArgument` on `26.4` and Brigadier argument types on
  older versions.
- `26.4` added a head-rotation field to `ClientboundEntityPositionSyncPacket`.
- `26.3` replaced the swing action in `ClientboundAnimatePacket` with
  `ClientboundSwingAnimationPacket` and introduced `PositionPath`.
- `26.2` moved `EntityType.PLAYER` to `EntityTypes.PLAYER`.

Test-tool note: the stock `playtestmc` protocol relay did not know about the
`26.4` `setup_compression` login packet or its deferred compression activation
and `26.4`'s new graphics backend selection. A temporary local test-only patch
was used to complete those two client joins and then reverted; it was not part
of AntiESP.

## Raw evidence (local paths from the test runs)

- 1.21.11 PlayerESP report: `/tmp/opencode/pt-antiesp-5-report.json`
- 1.21.11 PlayerESP client log:
  `/tmp/opencode/pt-antiesp-1/instances/1.21.11-fabric-0.20.1/logs/playtest-2026-12-26T12-41-25-975Z.log`
- 1.21.11 PlayerESP packet log:
  `/tmp/opencode/pt-antiesp-1/instances/1.21.11-fabric-0.20.1/packets.jsonl`
- Rebuilt 1.21.11 client join report: `/tmp/opencode/pt-1.21.11-report.json`
- 26.1 report: `/tmp/opencode/pt-26.1-report.json`
- 26.2 report: `/tmp/opencode/pt-26.2-report.json`
- 26.3 report: `/tmp/opencode/pt-26.3-report.json`
- 26.4 report: `/tmp/opencode/pt-render-26.4-report.json`
- 26.4.1 report: `/tmp/opencode/pt-render-26.4.1-report.json`
- Server logs: `/tmp/opencode/antiesp-server/server.log` and
  `/tmp/opencode/srv-<mc>/server.log`
- Built jars: `build/libs/antiesp-1.0.0+<mc>.jar`
