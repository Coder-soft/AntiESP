<img src="assets/icon.svg" width="64" height="64" alt="">

# AntiESP

AntiESP is a server-side (common) Fabric mod for **Minecraft 1.21.11** that floods
client-side player ESP mods with fake, invisible player entities.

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
2. `ClientboundAddEntityPacket` with `EntityType.PLAYER`, which makes the client
   construct a real `RemotePlayer` (`instanceof Player`).
3. `ClientboundSetEntityDataPacket` with:
   - shared flags = invisible (`0x20`) and sometimes sneaking (`0x02`);
   - health = `20.0`, so `LivingEntity#isAlive()` and health-based filters pass;
   - random player model customisation bits (skin parts).
4. Every `updateIntervalTicks` ticks: `ClientboundEntityPositionSyncPacket`,
   `ClientboundRotateHeadPacket`, occasional crouch metadata updates and
   `ClientboundAnimatePacket` arm swings.
5. Optional churn (`decoyLifetimeSeconds`) so decoys periodically disappear and new
   names/UUIDs appear; `listed` optionally adds/removes them from the tab list.

Because the client constructs a genuine `RemotePlayer`, there is no
`instanceof Player` loophole for PlayerESP to exploit. Because the decoys are
invisible, players without an ESP cannot see them; ESP mods that force glowing still
render their outlines (the exact vanilla behaviour for invisible glowing entities).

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

- Minecraft `1.21.11`, Fabric Loader `>=0.20.1`, Fabric API `0.141.7+1.21.11`
- Java 21+ at runtime. The Gradle build uses Fabric Loom `1.20-SNAPSHOT`, which
  currently requires Java 25 to run Gradle:

```bash
JAVA_HOME=/usr/lib/jvm/java-25-openjdk PATH=/usr/lib/jvm/java-25-openjdk/bin:$PATH ./gradlew build
```

The output jar is `build/libs/antiesp-1.0.0.jar`. It is a regular mod: put it in
`mods/` together with Fabric API on a server (or in a singleplayer world) and it
starts working without any client-side installation.

## Verification with PlayerESP

The repository was tested against a Minecraft 1.21.11 Fabric dedicated server
running AntiESP + Fabric API and a Minecraft 1.21.11 Fabric client running Fabric API +
PlayerESP. See [TESTING.md](TESTING.md) for the test setup, captured evidence and
results.
