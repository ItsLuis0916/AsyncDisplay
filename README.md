# AsyncDisplay

Holograms, NPCs and display-entity models for Paper and Folia. Everything is drawn with packets, so nothing is added
to your world as a real entity. Objects are built in game with dialogs and an editor mode, and each one is a plain
YAML file.

<img src="assets/hero.jpg" alt="Two NPCs with linked holograms at a spawn" width="640">

## Highlights

- Text, item, block and image holograms with MiniMessage, per-player placeholders, frames and transitions
- NPCs with any skin, a rig with 40+ emotes, walk paths and labels that follow them
- Reactions when a player looks, walks up or clicks: glow, pop, sounds, messages, commands
- 3D menus and leaderboard rows that open a player profile
- A welcome tour with a camera flight and a talking guide
- Built in game with an editor, built for crowds, Bedrock support through Floodgate

<img src="assets/guide.webp" alt="Guided camera tour with a speech bubble" width="640">

More: [Showcase](documentation/showcase.md) with all pictures, the full [feature list](documentation/features.md).

## Requirements

- Paper, Folia or Leaf 26.x and Java 25
- [packetevents](https://github.com/retrooper/packetevents)
- Optional: PlaceholderAPI, Floodgate (Bedrock), a MineSkin API key (rig NPCs)

## Install

1. Take the jar from [Releases](https://github.com/ItsLuis0916/AsyncDisplay/releases) (or build it with `mvn package`, JDK 25), put it into `plugins/` together with packetevents and start the server.
   Step by step: [Getting started](documentation/getting-started.md).
2. Give editors `asyncdisplay.admin` (operators have it by default).

## Quick start

1. `/display create welcome` creates a text hologram in front of you.
2. `/display edit welcome` opens its dialog. Choose **Look**, write one line per row and press **Save**.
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
