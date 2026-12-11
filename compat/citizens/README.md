# Citizens adapter

Lets [Citizens](https://citizensnpcs.co) run on the Open Bukkit Layer without NMS mode. Citizens loads one
bridge per Minecraft version (`net.citizensnpcs.nms.<version>.util.NMSImpl`); this adapter
provides the Open Bukkit Layer's own bridge under that name. Its NPCs are the server's NPCs (`npc_spawn`, ABI
1.27): mob NPCs are mobs of their type, player NPCs are the server's player NPCs (a mannequin on
the server that clients see as a player with the NPC's skin). They move with the server's
pathfinding and physics; Citizens' own A* pathfinder (`useNewPathfinder`) steers them through
`mob_move_to`. Skins are fetched from Mojang's public profile services; Mojang's `authlib` comes
from Minecraft's server jar on the user's machine.

## Licence

GPL-3.0-only, like the Open Bukkit Layer it extends. It is the Open Bukkit Layer's own code written against
Citizens' bridge interface: it contains no code of Citizens (OSL-3.0), and the Citizens jar it
is compiled against (`libraries.txt`) is never shipped. It is built into its own jar
(`compat/openbukkit-compat-citizens.jar`), which the layer attaches only to Citizens.

## Known gaps

Bridge methods that do nothing or only part of what they do on Paper:

- Packet NPCs (`/npc packet`, `createPacketTracker`, `getPacketTracker`): not supported.
- Non-living NPC types (items, falling blocks, displays, armor stands): no controller.
- Version-specific traits Citizens' own bridge registers (`/npc cat`, `/npc panda`, ...): not
  registered.
- Per-player rotation (`sendPositionUpdate`): every viewer sees the same rotation.
- Scoreboard team packets for name tags (`sendTeamPacket`), camera (`sendCameraPacket`), anvil
  menus and menu titles, bounding box and dimension changes, no-physics, enderman anger,
  vertical movement, the movement inputs (`getXZMovement`): no effect.
- Skin layers (`setSkinFlags`): all layers are shown.
- Block breaking (`getBlockBreaker`): the block breaks at once.
- `canNavigateTo` does not search a path.
- Damage cooldowns other than Vanilla's 20 ticks (`setMaximumNoDamageTicks`): not supported.
