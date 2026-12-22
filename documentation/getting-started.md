# Getting started

## Requirements

- Paper, Folia or Leaf 26.x (the plugin declares `api-version: 26.2`, `folia-supported: true`)
- Java 25
- [packetevents](https://github.com/retrooper/packetevents) (required)
- PlaceholderAPI (optional, placeholders in text)
- Floodgate, usually together with Geyser (optional, Bedrock support, see [Bedrock](bedrock.md))
- A [MineSkin](https://mineskin.org) API key (optional, only for rig NPCs, see [NPC emotes and rig](emotes.md))

## Get the jar

Build it from the source with JDK 25 and Maven: run `mvn package` in the project folder, the jar is
`target/AsyncDisplay-<version>.jar`. Download packetevents (the `spigot` jar, 2.13.0 or newer) from its
[releases](https://github.com/retrooper/packetevents/releases).

## Install

1. Put packetevents and the AsyncDisplay jar into `plugins/`.
2. Start the server. `plugins/AsyncDisplay/` is created with its default files.
3. Give editors the permission `asyncdisplay.admin`. Operators have it by default: on a new server type
   `op <your name>` into the console.

When an update adds new keys, they are merged into `config.yml`, `messages.yml`, `gui/hologram.yml`, `gui/editor.yml`
and `templates.yml` on load. Values and lists you never changed follow the update, see [Files](files.md#updates).

## Your first hologram

1. `/display create welcome` creates a text hologram in front of you.
2. `/display edit welcome` opens its dialog. Choose **Look**, write one line per row (MiniMessage works) and press
   **Save**.
3. `/display editor` puts the editor tools into your hotbar.
4. With the Move tool, right click the hologram to grab it, look where you want it, left click to place it.
5. `/display undo` reverts the last change if needed. `/display editor` again leaves the mode.

`/ad` is an alias for `/display`. Object names use `a-z`, `0-9`, `_` and `-`, up to 48 characters.

The same hologram as a file, `objects/welcome.yml`:

```yaml
type: HOLOGRAM
content: TEXT
position: { world: world, x: 0.5, y: 64.0, z: 0.5, yaw: 0.0, pitch: 0.0 }
text:
  - "<#FFF59D>☀ <b>WELCOME</b> ☀"
  - "<white>Hello <#FCD600>%player%<white>!"
style:
  billboard: CENTER
  scale: 1.0
  view-distance: 128
  background: transparent
  shadow: true
```

Files are watched, so saving the file shows the change at once (see [Files](files.md)).

## Your first NPC

```
/display create guide npc
/display set guide skin Notch
/display set guide look.enabled true
/display set guide reactions.0.trigger NEAR
/display set guide reactions.0.effect EMOTE
/display set guide reactions.0.value wave
```

The NPC appears a few blocks in front of you and faces you. It looks at players within `look.radius`, and waves when
someone comes near. Skin names are player names; `viewer` shows every player their own skin, `none` the default skin.

For smooth arms and legs (waving, dancing, bowing) the NPC needs a rig, which needs a MineSkin key, see
[NPC emotes and rig](emotes.md). Without a rig the NPC still plays the simple fallback motions.

## Where to go next

- [Editor](editor.md): move, rotate and scale objects with the tools in your hotbar.
- [Objects](objects.md): every key of holograms, NPCs and models.
- [Reactions and templates](reactions.md): make objects react to looking, walking up and clicking.
- [Config reference](config.md): every setting with its default.
