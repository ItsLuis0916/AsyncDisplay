# Seats

Models and item/block holograms can have seats; a sofa gets one entry per place:

```yaml
seats:
  - { offset: [-0.6, 0.5, 0], yaw: 0 }   # seat surface, turns and scales with the object
  - { offset: [0.6, 0.5, 0], yaw: 0 }    # yaw = facing relative to the object
```

By command: `/display set sofa seats [{offset: [0, 0.5, 0], yaw: 0}]`.

Right-click the object (empty hand, `seats.require-empty-hand`) to sit on the free place you aim at, else the nearest
free one; sneak to stand up. One player per seat. Teleport, death, world change, quit and a moved or deleted seat stand the player up.
`/display reload` rereads `seats.yml` and the objects and stands up only those whose seat is gone or changed.

## Stairs and slabs

`/display seat add [x y z] [yaw]` makes stairs or a bottom slab sittable (default: the block you look at; stairs face
away from their back, slabs take your direction), `/display seat remove [x y z]` takes it away again. Block seats are
stored in `seats.yml`. If the file has a mistake, the console says so, the seats already loaded stay and `add`/`remove`
are refused until it is repaired and `/display reload` ran; the file is never overwritten.

`/display seat sit <player> <object[#n]>` and `/display seat stand [player]` do it by command; `n` counts the seats of an
object from 0.

## How it works

The mount is an invisible marker armor stand that is never saved. A real entity, not a packet mount: the server knows
the player sits, so everyone (late joiners and Bedrock through Geyser too) sees it, sneak dismounts the vanilla way and
nothing flickers. `seats.bedrock: false` refuses Bedrock players with a message.

## NPCs on seats

NPCs sit with `seat: <object>` or `seat: <object>#1`; the NPC takes that place, players cannot sit there. NPCs with a
walk path ignore `seat`. Rig NPCs play `seats.npc.rig-clip` (`sitting`) lowered by `seats.npc.rig-drop`; for bent knees
use `seated` with `rig-drop: 0.23`. `seats.npc.plain-drop` lowers NPCs without a rig.

```yaml
# npc_guard.yml
seat: sofa#1
```

## Settings

| `config.yml` | Default | Meaning |
|---|---|---|
| `seats.enabled` | `true` | Switch seats on |
| `seats.reach` | `4.5` | How far a player can reach a seat |
| `seats.hit-radius` | `0.55` | Size of the click zone of a seat |
| `seats.require-empty-hand` | `true` | The player must not hold an item |
| `seats.mount-offset` | `0.0` | Moves the mount up or down |
| `seats.max-per-object` | `16` | Most seats per object |
| `seats.target-range` | `6` | How far away the block can be that `/display seat add` and `remove` use |
| `seats.check-ticks` | `10` | How often seated players are checked |
| `seats.max-drift` | `0.05` | How far a seat may move before the player is stood up |
| `seats.bedrock` | `true` | Allow Bedrock players |
| `seats.blocks.stairs`, `seats.blocks.slabs` | `true` | Allow `/display seat add` on stairs and slabs |
| `seats.blocks.height` | `0.5` | Seat height of a block seat |
| `seats.npc.rig-clip` | `sitting` | Clip rig NPCs play on a seat |
| `seats.npc.rig-drop`, `seats.npc.plain-drop` | `0.0` | Lowering of rig and plain NPCs |
