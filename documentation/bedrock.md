# Bedrock

Bedrock players are detected through Floodgate. Without Floodgate, or with `bedrock.enabled: false`, they receive the
same output as Java players.

- Text holograms and NPC names are rendered in a separate flat layout (row spacing `bedrock.line-spacing`, 0.28). Glow,
  bob and spin reactions are not applied to it.
- `POP` grows the text on Bedrock too (`life.bedrock.pop: scale`, the default). Bedrock cannot interpolate, so the
  server sends one size per tick. It needs a Geyser that draws text displays as scalable text (builds from December
  2026 on). On an older Geyser nothing grows, use `tint` (colour `life.bedrock.pop-color`, default `#FFFF55`) or
  `bold` instead, or `none`. `bold` shows nothing on text that is already bold. A label attached to an NPC or model
  follows its carrier in the same way.
- Text size (`style.scale`) is ignored, Bedrock draws every row at its own name tag size.
- Transitions (FLIP, ROLL, SLIDE, ...) are a plain swap on Bedrock: the next frame appears at once.
- `skin: viewer` shows Bedrock players a default skin instead of their own.
- NPCs are plain player NPCs without a rig: emotes play the simple motions of [Emotes](emotes.md), and there is no glow
  outline.
- Image holograms are sent as item frames, Geyser may draw a frame border around each map, see
  [Images](images.md#bedrock).
- Item and block holograms show `bedrock.text` instead. Text holograms and NPC names with `bedrock.text` show those rows
  instead of their own text, frames or pages.
- `bedrock.visible: false` hides a hologram, model or NPC from Bedrock players completely.
- Heads, sprites and other object components are removed from Bedrock text. `bedrock.object-symbol` in `config.yml`
  puts a symbol in their place (empty by default).
- A row that is only spaces is sent empty and without background.
- Bedrock players always get one display per row, also for `animation.lines.per-line: false`, and one display that
  turns to them for `style.double-sided`.
- Collision is block sized, see [Collision](collision.md). Seats work through Geyser, `seats.bedrock: false` refuses them.
- The editor (`/display`, `/npc`, `/hologram`) reaches Bedrock players as Geyser forms. Icons are left out there
  (Geyser would print them as `[item/...]`), and light text colours on buttons are dropped, because Bedrock buttons
  are light grey.

## Per object

```yaml
bedrock:
  visible: true
  text:
    - "<white>Shop"
    - "<gray>Use /shop"
```

## Models

Models follow `bedrock.mode`:

| Mode | Bedrock players see |
|---|---|
| `SIMPLIFIED` (default) | The model without small parts (`models.bedrock.min-size`), at most `models.bedrock.max-parts` parts |
| `OFF` | Nothing |
| `HOLOGRAM` | The lines from `bedrock.text` instead of the model |

When a model has no part Bedrock can show, `bedrock.text` of the object or `models.bedrock.fallback-text` (empty by
default, so nothing; `<white><b>{name}` shows the object name) appears above it, with `models.bedrock.text-background` and `models.bedrock.text-shadow`. Geyser may
ignore text size and background: `models.bedrock.text-scale` sets the row spacing, so use bold or more lines for a
larger label.

| `config.yml` | Default | Meaning |
|---|---|---|
| `bedrock.enabled` | `true` | Detect Bedrock players and use the Bedrock layout |
| `bedrock.line-spacing` | `0.28` | Row spacing of the flat layout |
| `bedrock.object-symbol` | empty | Symbol that replaces heads and sprites |
| `models.bedrock.max-parts` | `300` | Most parts a Bedrock player gets |
| `models.bedrock.min-size`, `max-size` | `0.4`, `1.6` | A part is shown only when its size fits between these edge lengths (blocks) |
| `models.bedrock.min-coverage` | `0.5` | Share of the model's volume the shown parts must cover; below it Bedrock players get the label instead of parts |
| `models.bedrock.unseen-blocks` | list | Block types without a Bedrock look (air, head, banner, ...) |
| `models.bedrock.text-gap` | `0.35` | Distance of the label above the model |
| `models.bedrock.text-scale` | `1.5` | Row spacing of the label |
| `models.bedrock.text-background`, `text-shadow` | `#b0000000`, `true` | Look of the label |
| `models.bedrock.fallback-text` | `[]` | Label of models without a visible part, `{name}` is the object name |
| `life.bedrock.pop`, `life.bedrock.pop-color` | `scale`, `#FFFF55` | What `POP` does on Bedrock |
