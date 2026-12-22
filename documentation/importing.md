# Importing

## BDEngine

![A model](../assets/model-spin.gif)

- By export id: `/display import <6-digit id> [name]` downloads the export from block-display.com, stores it in
  `models/` and creates the model in front of you. Export ids expire after about 10 minutes.
- By file: put the export JSON into `models/` and run `/display import <file name without .json> [name]`.

Models published by others are subject to the Block Display License chosen by their author (BY, BY-NC, BY-ND or
BY-NC-ND). Check it before use: https://block-display.com/bdl-licenses

The download is limited by `models.api.timeout-seconds` (20) and `models.api.max-bytes` (8 MiB), the address is
`models.api.url`. A model has at most `models.max-parts-per-model` (2000) parts.

An imported model is a plain object file with `type: MODEL` and `model: <file name>`:

```yaml
type: MODEL
model: fg_mill
position: { world: world, x: 160.5, y: -60.0, z: 180.5, yaw: 180.0, pitch: 0.0 }
style: { scale: 3.0, view-distance: 128 }
animation:
  trigger: LOOP
  clip: spin
```

Clips inside the model file can have a sound track, see `animation.sound` in [Objects](objects.md#model).

## Capture

`/display capture [radius] [name]` turns the block, item and text display entities around you into a model (default
radius 3, maximum 16 blocks, `models.capture.*` in `config.yml`). **The captured entities are removed from the world.** `/display undo` removes the model but does not bring them back.
On Folia only entities in your current region are taken. In editor mode the Create tool does the same with sneak + swap
hands.

## FancyNpcs, FancyHolograms, AsyncHoloAnim

1. Keep the old plugin folders (`FancyNpcs`, `FancyHolograms`, `AsyncHoloAnim`) in `plugins/`.
2. Run `/display import fancy --dry`. It reports what would be imported and what would be left out, and writes nothing.
3. Run `/display import fancy`.
4. Remove the old plugins, otherwise everything shows twice.

Folder names and conversion settings are under `import` in `config.yml`, see [Config reference](config.md#import).
Imported objects get the suffix from `import.suffix` (`-fancy`) when the name is taken. Fancy NPC `ANY_CLICK` actions
become `CLICK` [reactions](reactions.md#one-reaction-for-both-buttons). An import can be undone with `/display undo`.

A hologram linked to an NPC keeps the height FancyHolograms last saved for it. When that position is missing, in another
world or more than one block beside the NPC, `import.linked-offset-y` is used. Item components of holograms and NPC
equipment are imported; a component that cannot be converted is left out and listed in the report, as is the item data
of the old `meta` format (before 1.20.5).
