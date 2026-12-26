# Testing AntiESP with PlayerESP

AntiESP was verified in a real Minecraft **1.21.11** client against
[`coder-soft/playeresp`](https://github.com/coder-soft/playeresp).

## Test setup

### Server

- Minecraft `1.21.11` dedicated server, Fabric Loader `0.20.1`
- Fabric API `0.141.7+1.21.11`
- AntiESP `1.0.0`, default `config/antiesp.json` (`enabled=true`,
  `decoysPerPlayer=24`, `radius=12.0`, `invisible=true`, `listed=false`)
- `online-mode=false`, port `25575`, flat world, `playtest` opped at level 4

### Client mods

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

### Launch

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

## Results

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

## Raw evidence (local paths from the test run)

- Report: `/tmp/opencode/pt-antiesp-5-report.json`
- Client log:
  `/tmp/opencode/pt-antiesp-1/instances/1.21.11-fabric-0.20.1/logs/playtest-2026-12-26T12-41-25-975Z.log`
- Packet log:
  `/tmp/opencode/pt-antiesp-1/instances/1.21.11-fabric-0.20.1/packets.jsonl`
- Server log: `/tmp/opencode/antiesp-server/server.log`
- Built jar: `build/libs/antiesp-1.0.0.jar`
