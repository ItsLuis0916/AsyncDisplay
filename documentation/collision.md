# Collision

Objects can stop players from walking through them. No blocks are placed in the world: Java players get invisible
shulkers as packet entities, Bedrock players get client-side barrier blocks.

```yaml
collision:
  mode: PARTS
  padding: 0.0
```

| Key | Meaning |
|---|---|
| `collision.mode` | `OFF`, `BOX` (one box around the object) or `PARTS` (a box per larger model part, merged). Default: `BOX` for models, `OFF` for NPCs and holograms (`collision.defaults` in `config.yml`). NPCs and holograms treat `PARTS` like `BOX` |
| `collision.padding` | Blocks added on every side, negative shrinks (-0.5 to 2) |

Also under **Collision** in the dialog.

| `config.yml` | Default | Meaning |
|---|---|---|
| `collision.range` | `16` | Only players this close to the object get its collision |
| `collision.max-boxes` | `24` | Most shulkers per object. `PARTS` uses at most a third of it as boxes |
| `collision.min-size` | `0.25` | Smallest shulker edge in blocks. Shulkers are cubes of at most 3 blocks, so long thin boxes become a row of cubes |
| `collision.min-part-size` | `0.3` | `PARTS`: smaller parts are ignored |
| `collision.merge-slack` | `0.1` | `PARTS`: boxes are merged while that adds no more than this volume |
| `collision.stand-without-kick` | `true` | Cancel the "flying is not enabled" kick for players standing on a collision |
| `collision.defaults.model`, `.npc`, `.hologram` | `BOX`, `"OFF"`, `"OFF"` | Mode of objects without their own `collision.mode` |
| `collision.bedrock.enabled` | `true` | Bedrock collision |
| `collision.bedrock.block` | `minecraft:barrier` | Block shown to Bedrock players |
| `collision.bedrock.min-overlap` | `0.3` | Share of a block a box must cover |
| `collision.bedrock.max-blocks` | `64` | Most blocks per player |
| `collision.bedrock.refresh-millis` | `2000` | How often the blocks are refreshed |

Write `"OFF"` in quotes in YAML, otherwise it is read as `false`.

## Good to know

- Boxes are axis aligned. A model turned by 45 degrees gets a wider box; use `PARTS` for arches, lamps with arms and
  other shapes you walk under.
- Collision uses the resting pose of a model, not its animation.
- Bedrock collision is block sized and only replaces air. Geyser draws invisible shulkers and cannot seat them on
  display entities, so Bedrock does not get the shulkers.
- A click on a collision counts as a click on the object. While you grab an object in editor mode, its collision is off
  for you.
- Dialog buttons live in lists in `gui/hologram.yml`, and lists are not merged on update: delete that file once to get
  the **Collision** button.
