<img src="assets/icon.svg" width="64" height="64" alt="">

# AntiESP

AntiESP is a server-side (common) Fabric mod for **Minecraft 1.21.11 and every
stable 26.x release (26.1 through 26.4.1)** that floods client-side player ESP
mods with fake, invisible player entities.

Around every connected player the server spawns a configurable swarm of decoy
`RemotePlayer` entities. They are sent only to that player's connection, orbit around
them, crouch, swing their arms and turn their heads. Normal clients cannot see them
because their shared flags include the vanilla invisibility bit.

## Why this works against PlayerESP

We audited [`coder-soft/playeresp`](https://github.com/coder-soft/playeresp) as the
reference target. Its entire detection surface is:

- `Entity#isCurrentlyGlowing` is mixin-forced to `true` for any non-local `Player`
  that is on the client side while ESP is enabled.
- `Entity#getTeamColor` is mixin-forced to `0xFF0000` (red).
- Vanilla `LivingEntityRenderer#getRenderType` then returns `RenderTypes.outline`
  for invisible glowing living entities, so the entity renders as a red outline
  through walls.

PlayerESP does **not** check tab-list visibility, entity metadata, health, ping,
gamemode or whether the player exists on the server. It only asks "is this a
non-local `Player` on the client?".

AntiESP therefore emits the same protocol sequence a real server uses for a joining
player, directly to one viewer:

1. `ClientboundPlayerInfoUpdatePacket` with `ADD_PLAYER` and a random profile
   (this must precede the spawn, otherwise the client drops the `EntityType.PLAYER` spawn).
2. `ClientboundAddEntityPacket` with the player entity type, which makes the client
   construct a real `RemotePlayer` (`instanceof Player`).
3. `ClientboundSetEntityDataPacket` with:
   - shared flags = invisible (`0x20`) and sometimes sneaking (`0x02`);
   - health = `20.0`, so `LivingEntity#isAlive()` and health-based filters pass;
   - random player model customisation bits (skin parts).
4. Every `updateIntervalTicks` ticks: a position-sync packet,
   `ClientboundRotateHeadPacket`, occasional crouch metadata updates and arm-swing
   packets.
5. Optional churn (`decoyLifetimeSeconds`) so decoys periodically disappear and new
   names/UUIDs appear; `listed` optionally adds/removes them from the tab list.

Because the client constructs a genuine `RemotePlayer`, there is no
`instanceof Player` loophole for PlayerESP to exploit. Because the decoys are
invisible, players without an ESP cannot see them; ESP mods that force glowing still
render their outlines (the exact vanilla behaviour for invisible glowing entities).

Minecraft changed the packet API across the 26.x line, so a small compatibility
layer (`src/versions/`) selects the right implementation at build time:

- `pre-26.2` (1.21.11 and 26.1.x): `EntityType.PLAYER`, legacy position-sync and
  `ClientboundAnimatePacket` swing actions.
- `26.2`: `EntityTypes.PLAYER`, otherwise the same packet flow.
- `26.3`: `EntityTypes.PLAYER`, `ClientboundEntityPositionSyncPacket` with
  `PositionPath`, and `ClientboundSwingAnimationPacket` instead of swing actions in
  `ClientboundAnimatePacket`.
- `26.4`: same as 26.3 with the extra head-rotation field on the position-sync
  packet and the relocated command permission constant.

## Configuration

`config/antiesp.json` (created with defaults on first launch):

| Field | Default | Description |
| --- | --- | --- |
| `enabled` | `true` | Master switch. |
| `decoysPerPlayer` | `24` | Decoys spawned around each viewer (0-128). |
| `radius` | `12.0` | Maximum orbit radius in blocks (1-64). |
| `minRadius` | `2.5` | Minimum orbit radius. |
| `heightSpread` | `5.0` | Random vertical offset range above the viewer. |
| `invisible` | `true` | Set the vanilla invisibility flag on decoys. |
| `listed` | `false` | Include decoys in the viewer's tab list. |
| `updateIntervalTicks` | `2` | Position/rotation resend interval. |
| `orbitSpeed` | `0.45` | Base angular orbit speed. |
| `spawnBatchPerTick` | `4` | Decoys spawned per tick until the target is reached. |
| `decoyLifetimeSeconds` | `0` | Average lifetime for churn (`0` = never expire). |

## Commands

`/antiesp status` shows the active configuration and your decoy count.

Operator (permission level 2 / gamemaster) commands:

- `/antiesp toggle on|off`
- `/antiesp count <0-128>`
- `/antiesp radius <1-64>`
- `/antiesp invisible on|off`
- `/antiesp listed on|off`
- `/antiesp respawn`
- `/antiesp clear` (removes decoys and disables the mod until re-enabled)

Changes are saved to `config/antiesp.json`.

## Requirements and building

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

The output jars are `build/libs/antiesp-1.0.0+<minecraft_version>.jar` (plus
matching `-sources.jar` files). Each jar is a regular mod: put the jar matching your
server's Minecraft version in `mods/` together with Fabric API and it starts working
without any client-side installation.

The GitHub Actions workflow builds the full matrix and uploads one artifact per
Minecraft version.

## Verification with PlayerESP

The repository was verified against a Minecraft 1.21.11 Fabric dedicated server
running AntiESP + Fabric API and a Minecraft 1.21.11 Fabric client running Fabric API +
PlayerESP. See [TESTING.md](TESTING.md) for the test setup, captured evidence and
results, along with the 26.x runtime smoke tests.
