# AsyncDisplay documentation

AsyncDisplay draws holograms, NPCs and display-entity models with packets only. Every object is one YAML file in
`plugins/AsyncDisplay/objects/` and can be edited in game or by hand.

This documentation describes the current release. The short overview with pictures is in the [main README](../README.md).

## Start here

| Page | What you find there |
|---|---|
| [Getting started](getting-started.md) | Requirements, install, your first hologram and NPC |
| [Editor](editor.md) | Editor mode, the nine tools, dialogs, grid, undo and trash |
| [Objects](objects.md) | Hologram, NPC and model keys, frames as one block, attach and link, `/display set` |
| [Images and QR codes](images.md) | Pictures from files or links and QR codes on maps |
| [Text and MiniMessage](text.md) | Colours, gradients, heads, legacy codes, placeholders, per-player text |

## Making things move

| Page | What you find there |
|---|---|
| [Animations and text effects](animations.md) | Frames, transitions, progress bar, clickable pages, text effects |
| [Reactions and templates](reactions.md) | Triggers, effects, timing, click range, built-in templates |
| [NPC emotes and rig](emotes.md) | Every emote, chains, idle pool, writing your own in `rig/emotes.yml` |
| [Sounds](sounds.md) | Sound budget, emote, transition, text effect and reaction sounds |

## World interaction

| Page | What you find there |
|---|---|
| [Menus in the world](menus.md) | Panels of buttons with pages per player, hover, click actions, in front of NPCs |
| [Seats](seats.md) | Sit on models, stairs and slabs, NPCs that sit |
| [Collision](collision.md) | Solid objects without placing blocks |
| [View distance and performance](performance.md) | Render ranges, level of detail, entity budget, measuring |

## Everything else

| Page | What you find there |
|---|---|
| [Packs](packs.md) | Save a group or selection as one zip and place it again, on this or another server |
| [Importing](importing.md) | BDEngine models, capture, FancyNpcs, FancyHolograms, AsyncHoloAnim |
| [Bedrock](bedrock.md) | What Bedrock players see and how to tune it |
| [Statistics](statistics.md) | How often each object is seen and clicked, and by how many players |
| [Commands](commands.md) | Every `/display` subcommand |
| [Permissions](permissions.md) | The one permission |
| [Developer API](api.md) | Objects, temporary per-player objects and events from your own plugin |
| [Config reference](config.md) | Every `config.yml` option with its default |
| [Files](files.md) | The plugin folder, what is reloaded live, what is merged on update |
| [FAQ and troubleshooting](faq.md) | MineSkin key, rig after upload, click range, missing buttons and more |

## Conventions

- Paths are relative to `plugins/AsyncDisplay/` unless they start with `src/`.
- `style.scale` means the key `scale` inside the `style` section of an object file.
- A number inside a key (`animation.frames.0.text`) is a list position counted from 0.
- Durations ending in `-millis` are milliseconds, `-ticks` are server ticks (20 per second).
- `<#RRGGBB>` in examples is a MiniMessage hex colour, see [Text and MiniMessage](text.md).
