# AsyncDisplay documentation

AsyncDisplay draws holograms, NPCs and display-entity models with packets only. Every object is one YAML file in
`plugins/AsyncDisplay/objects/` and can be edited in game or by hand.

This documentation describes the current release. The short overview with pictures is in the [main README](../README.md).

## Start here

| Page | What you find there |
|---|---|
| [Showcase](showcase.md) | All pictures and recordings |
| [Feature list](features.md) | Everything the plugin can do, in one list |
| [Getting started](getting-started.md) | Requirements, install, your first hologram and NPC |
| [Editor](editor.md) | Editor mode, the nine tools, dialogs, grid, undo and trash |
| [Objects](objects.md) | Hologram, NPC and model keys, frames as one block, attach and link, `/display set` |
| [Images and QR codes](images.md) | Pictures from files or links and QR codes on maps |
| [Text and MiniMessage](text.md) | Colours, gradients, heads, legacy codes, placeholders, per-player text |

## Making things move

| Page | What you find there |
|---|---|
| [Animations and text effects](animations.md) | Pages with transitions, progress bar, text effects |
| [Reactions and templates](reactions.md) | Triggers, effects, timing, click range, built-in templates |
| [NPC emotes and rig](emotes.md) | Every emote, chains, idle pool, writing your own in `rig/emotes.yml` |
| [Sounds](sounds.md) | Sound budget, emote, transition, text effect and reaction sounds |

## World interaction

| Page | What you find there |
|---|---|
| [Menus in the world](menus.md) | Panels of buttons with pages per player, hover, click, in front of NPCs |
| [Seats](seats.md) | Sit on models, stairs and slabs, NPCs that sit |
| [Welcome tour](tour.md) | A camera flight over the spawn with a guide NPC and a speech bubble for new players |
| [Collision](collision.md) | Solid objects without placing blocks |
| [View distance and performance](performance.md) | Render ranges, level of detail, entity budget, measuring |

## Everything else

| Page | What you find there |
|---|---|
| [Importing](importing.md) | BDEngine models, capture, FancyNpcs, FancyHolograms, AsyncHoloAnim |
| [Bedrock](bedrock.md) | What Bedrock players see and how to tune it |
| [Commands](commands.md) | Every `/display` subcommand |
| [Permissions](permissions.md) | Every permission and its default |
| [Developer API](api.md) | Objects, temporary per-player objects and events from your own plugin |
| [Config reference](config.md) | Every `config.yml` option with its default |
| [Files](files.md) | The plugin folder, what is reloaded live, what is merged on update |
| [FAQ and troubleshooting](faq.md) | MineSkin key, rig after upload, click range, missing buttons and more |

## Conventions

- Paths are relative to `plugins/AsyncDisplay/` unless they start with `src/`.
- `style.scale` means the key `scale` inside the `style` section of an object file.
- A number inside a key (`pages.0.0`) is a list position counted from 0.
- Durations ending in `-millis` are milliseconds, `-ticks` are server ticks (20 per second).
- `<#RRGGBB>` in examples is a MiniMessage hex colour, see [Text and MiniMessage](text.md).
