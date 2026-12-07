# AsyncDisplay

Holograms, NPCs and display-entity models for Paper and Folia. Everything is drawn with packets, so nothing is added
to your world as a real entity. Objects are built in game with dialogs and an editor mode, and each one is a plain
YAML file.

![NPCs with linked holograms, glow on look](assets/hero.jpg)

## Showcase

**Text holograms**: MiniMessage colours and gradients, per-player placeholders, heads, backgrounds, item and block displays.

![Hologram styles](assets/hologram-styles.jpg)

| Text effects | Page transitions |
|---|---|
| ![Text effects](assets/text-effects.gif) | ![FLIP transition](assets/transitions-flip.gif) |
| Typewriter, scramble, rainbow, wave, gradient and counter, per row. | Frames with FLIP, ZOOM, ROLL, BLINDS, CUBE, SWING, DROP, PUSH and more. |

| NPCs with rig and emotes | Reactions |
|---|---|
| ![Dance emote](assets/emote-dance.gif) | ![Glow and pop on look](assets/reactions-look.gif) |
| Smooth arms and legs, 40+ emotes, chains and your own clips. | Glow, pop, sounds, messages and commands when a player looks, walks up or clicks. |

| Models | Editor |
|---|---|
| ![Spinning model](assets/model-spin.gif) | ![Object dialog](assets/editor-dialog.jpg) |
| Import BDEngine models or capture displays, play their clips. | Dialogs for everything and a hotbar editor with nine tools. |

## Features

- Image holograms from files, links or QR codes, painted sharp onto maps (packets only)
- Text, item and block holograms; frames, transitions, progress bar, clickable lines, pages a click turns per player, `[if:]` lines, per-viewer placeholders
- NPCs with any skin, entity type, glow, pose, equipment, walk paths and click actions, plus a label above the head that follows them (picked in the dialog, height by slider)
- Rig NPCs: item-display bodies with elbows and knees, more than 40 emotes, chains, idle pool, your own clips in `rig/emotes.yml`
- Reactions on any object: look, near, leave, click, idle; pop, glow, sway, bounce, sound, particles, emotes, messages, commands
- A click hint in the action bar while a player looks at something clickable, own text per object
- Countdowns in any text: to a date, daily, on weekdays, hourly, every few minutes or from a placeholder, with an end text
- Reactions can be limited with `if:` conditions (permission or placeholder), and click actions can send players to another server, teleport them or give items
- Display-entity models with clips, sounds, level of detail and optional collision
- Menus in the world: text, item and block buttons in a grid or list, hover glow, click actions, pages per player with a fold between them, a Back button, `if:` per button, in front of an NPC
- Seats on models, stairs and slabs
- Editor mode with Move, Rotate, Size, Create, Edit, Delete, Undo and Grid tools; your inventory is saved and restored
- Dialogs with a line-by-line text editor, colour swatches, an emote picker sorted by kind, sound and skin preview, version history, and `/npc` and `/hologram` shortcuts
- Spawn NPC template: an NPC with a label, reactions and click action in one step (`/npc create`)
- Copy the style or reactions of one object to others with `/display copy`
- Groups and favourites in the object list; search by name, group, type or text
- Statistics per object: seen, clicked and players for today, 7 days and in total
- Show a group only on set dates, weekdays and hours, or turn it off
- Edit several objects together: select in the list, by group or with the Edit tool, then change, move or delete them in one undo step
- Packs: save a group or selection with its skins, models and own emotes as one zip, place it anywhere turned with your view, in one undo step
- Importer for FancyNpcs, FancyHolograms and AsyncHoloAnim; BDEngine import and capture
- Bedrock support through Floodgate with separate layouts
- Developer API: create and change objects from your own plugin, temporary per-player objects, click, look, near and change events
- Built for crowds: entity budget, level of detail, view cone, merged lines, shared placeholders

## Requirements

- Paper, Folia or Leaf 26.x and Java 25
- [packetevents](https://github.com/retrooper/packetevents)
- Optional: PlaceholderAPI, Floodgate (Bedrock), a MineSkin API key (rig NPCs)

## Install

1. Put packetevents and the AsyncDisplay jar into `plugins/` and start the server.
2. Give editors `asyncdisplay.admin` (operators have it by default).

## Quick start

1. `/display create welcome` creates a text hologram in front of you.
2. `/display edit welcome` opens its dialog. Write one line per row under **Text** and save.
3. `/display editor` puts the editor tools into your hotbar. Right click grabs, left click places.
4. `/display create guide npc` makes an NPC; `/display set guide skin Notch` gives it a skin.
5. `/display undo` reverts the last change.

## Documentation

The full documentation is in [`documentation/`](documentation/README.md):
[Getting started](documentation/getting-started.md) ·
[Editor](documentation/editor.md) ·
[Objects](documentation/objects.md) ·
[Text and MiniMessage](documentation/text.md) ·
[Animations and text effects](documentation/animations.md) ·
[Reactions and templates](documentation/reactions.md) ·
[NPC emotes and rig](documentation/emotes.md) ·
[Sounds](documentation/sounds.md) ·
[Seats](documentation/seats.md) ·
[Collision](documentation/collision.md) ·
[Performance](documentation/performance.md) ·
[Importing](documentation/importing.md) ·
[Bedrock](documentation/bedrock.md) ·
[Commands](documentation/commands.md) ·
[Config reference](documentation/config.md) ·
[FAQ](documentation/faq.md) ·
[Development history](documentation/history.md)

## License

GPL-3.0, see [LICENSE](LICENSE).

Not affiliated with Mojang or Microsoft. Minecraft is a trademark of Mojang Synergies AB.
