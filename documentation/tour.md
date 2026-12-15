# Welcome tour

A short guided tour for new players. On their first join the camera lifts off the player's head, flies over the spawn
station by station and lands exactly where they stood. A guide NPC walks at normal speed to every station and talks
while it walks: its speech bubble types the text of the next station as soon as the guide sets off. At the station the
player gets a title, a chat line and a sound. Only the player on the tour sees the camera, the guide and the bubble;
everyone else sees nothing, not even the player (the tour player is hidden for them while the tour runs).

Java players only. Bedrock players (Floodgate) skip the tour silently, see [Bedrock](bedrock.md).

## How it works

- The player stays in survival and never moves. They sit on an invisible seat that is removed afterwards, so the client
  keeps sending its mouse look and its keys. The server sends no teleport and no gamemode change to the real player.
- The client is told to look through an invisible armor stand that exists on that client only (a packet camera) and gets a
  client-side spectator game mode, which hides the crosshair, the hand and the hotbar. The camera moves with packets, one
  per tick, never with a teleport in the world.
- The player is invulnerable and invisible while the tour runs. Both flags are put back at the end. The old values are
  also kept on the player, so a crash or a hard kill cannot leave them stuck: the next join puts them back.
- Chunks around the camera must be loaded on the client. Keep stations inside the player's view distance.
- While the tour runs, the camera is the viewer for every hologram, NPC and board: view distance, animation distance,
  text level of detail, the view cone and the entity budget are all measured from the camera (a little ahead of it
  while it flies, `tour.look-ahead-millis`), not from the player's head. Everything near the next station is therefore
  spawned and animated when the camera arrives. After the tour the player is the viewer again. The look hint in the
  action bar is switched off during the tour.

## Starting

| Trigger | Details |
|---|---|
| First join | `on-first-join` in `tour.yml`, after `join-delay-ticks`. Players listed in `tour-seen.yml` do not see it again |
| `/tour` | Any player with `asyncdisplay.tour` (default: everyone), as often as they like. Needs `enabled: true` |
| `/tour start <player>` | Admin: starts it for a player, even when `enabled` is `false` |
| `/tour reset <player>` | Admin: forgets that the player saw it, so the first-join tour runs again |
| Editor | **Watch now** in the Tour page starts it for you from the station you are editing |

A player who ends the tour early (Shift, `/tour skip`) and a player who watches it to the end are both saved as seen.
Quitting, dying and changing world end it without saving, so it starts again on the next join.

The tour does not start while the player rides something, sleeps, is dead, or is in another world than `world`.

The player is never moved. If the player stands farther than `tour.max-fly-distance` blocks from the first station camera, or a wall is in the way (house, roof), the camera cuts to the first station instead of flying there, and the guide appears there at once. The way back works the same: the camera cuts to the player when the last station is too far away or the line is blocked.

While the camera turns on its own between stations, turning the mouse against that direction by `tour.look-break-degrees` degrees stops the automatic turn: the current view is frozen and stays free to look around until the next station, where the automatic turn starts again smoothly. Turning along with it changes nothing.

## Keys

The player sits, so the keys arrive as normal input.

| Key | Effect |
|---|---|
| Mouse | Look around freely. The camera turns by how far the player turned the mouse and drifts back to the station's direction when the next flight starts |
| W (held) | Faster: the walk, the typing and the wait are shortened by `tour.fast-factor` |
| Shift (held) | End the tour. A bar in the action bar fills in `tour.exit-hold-millis` (600 ms); the camera then glides home |

`/tour skip` ends the tour the same way. If the player is farther away than the client can see (view distance, counted from the farthest station camera), `/tour` answers `tour.start-far` and does not start. Chat and commands stay usable the whole time. The action bar only carries the key hint
(`tour.hint` in `messages.yml`).

## Ending and cleaning up

The camera flies back to the exact spot and direction where the player stood, then the client is given its own view, game
mode, inventory and abilities again. Quit, death, a world change, `/display reload`, plugin disable and a server stop clean up
the same way (camera, seat, guide, bubble, hidden state, invulnerable and invisible flags) without the flight home.
If anything throws during the tour it ends and logs the error; a player never stays in the camera.

## What a station shows

Everything is optional per station; an empty value switches that channel off.

| Channel | Key | When |
|---|---|---|
| Speech bubble | `text` | From the moment the guide sets off until it has said everything. Max two lines are shown, the bubble grows with the distance to the camera, is readable through blocks and has a small pointer (`▼`) down to the guide. It has the final size of the page from the first letter; the text only types into it |
| Title and subtitle | `title`, `subtitle` | When the camera arrives. Keep the title to three words |
| Chat | `chat` | When the camera arrives, one line per entry. MiniMessage works, so `<click:run_command:/kit>` makes a command clickable |
| Sound | `sounds` | When the camera arrives |
| Speaking sound | `voice` | A soft plop for every word. Missing = `tour.sounds.word`, `""` = off |

## tour.yml

The file in the plugin folder. `/display reload` rereads it. The jar ships a generic three-station sample with
`enabled: false`.

```yaml
enabled: true            # /tour and the first-join trigger only work when true
on-first-join: true
join-delay-ticks: 60     # wait after joining so the client has its chunks
world: world             # the tour only runs in this world, empty = any
walk-speed: 4.3          # the guide's speed in blocks per second (about a player's walk)
stations:
  - name: Spawn overview
    camera: "0.5 -52 34 180 14"     # x y z yaw pitch, the camera's eye position
    npc: "0.5 -60 14.5 0"           # x y z yaw, where the guide stops (feet)
    via:                            # optional: the guide walks through these points on the way
      - "13.5 -60 3.5"
    title: "<#00B0FF><bold>WELCOME" # shown when the camera arrives
    subtitle: "<gray>Your quick tour"
    chat:
      - "<white>Hi <#FCD600>{player}<white>, this tour shows you the best spots."
    text:                           # speech bubble, one entry per page, typed one after the other
      - "Hi {player}! I'm your guide."
    sounds:                         # played when the camera arrives, sound [volume] [pitch]
      - "entity.experience_orb.pickup 0.6 1.2"
    fly-ms: 2500                    # least time for the walk and the flight (at least 200)
    hold-ms: 2500                   # least time to stay; it also waits until the text is said
```

| Key | Default | |
|---|---|---|
| `enabled` | `false` | Switches `/tour` and the first-join trigger |
| `on-first-join` | `true` | Run it once for every player not listed in `tour-seen.yml` |
| `join-delay-ticks` | `60` | Delay after the join |
| `world` | empty | World name |
| `walk-speed` | `4.3` | Blocks per second, 0.5 to 20 |
| `stations[].name` | `station-<n>` | Shown in the editor |
| `stations[].camera` | required | `x y z yaw pitch` |
| `stations[].npc` | none | `x y z yaw`. Without it the guide stays where it is |
| `stations[].via` | none | Points `x y z` the guide walks through before it reaches `npc`, to get around trees and houses |
| `stations[].text` | none | A list of pages or one string. `%placeholders%` and `{player}` work, MiniMessage colours work |
| `stations[].title`, `subtitle` | empty | Title and subtitle, same placeholders |
| `stations[].chat` | none | Chat lines, same placeholders. The format is `tour.chat` in `messages.yml` |
| `stations[].sounds` | none | List of `sound volume pitch` |
| `stations[].voice` | `tour.sounds.word` | Speaking sound, `""` = none |
| `stations[].fly-ms` | `2500` | Least time for the walk and the camera flight |
| `stations[].hold-ms` | `1500` | Least time at the station after arriving |

A station without a valid `camera` is skipped and the console says which one and why; an invalid `npc` or `via` point only
drops that point. The rest of the tour still runs. Hand-edited files are fine, the editor writes the same format
(comments are not kept when the editor saves).

The camera flies to the station with an ease in and out. The guide walks to its point at `walk-speed` on the same clock,
straight or through the `via` points, and turns to the direction in `npc` when it arrives. The flight takes as long as the
walk needs (at least `fly-ms`), so the camera arrives with the guide. The text of the station starts when the guide sets
off. If the text is shorter than the walk, the station only waits `hold-ms`; if it is longer, it waits for the rest. The
walking animation is the normal player walk the client plays for a moving player.

## Editor

`/display tour`, or the **Tour** button on the main dialog, opens the Tour page. Esc goes back to the previous dialog.

- Tour on or off, show on first join, seconds after joining, the world, the guide's speed.
- One button per station, **Add station here** (camera at your eyes and direction, the guide three blocks in front of
  you), **Watch now**.
- On a station: name, speech bubble (one page per line), arrival sounds (one per line, **Choose sound** uses the sound
  picker), title, subtitle, chat lines (one per line), speaking sound (`default`, `off` or a sound), flight and stay in
  seconds. `via` points are only edited by hand. **Camera: my position** takes your eye position and direction, **Guide: stand here** takes your
  feet and your yaw. **Move up** and **Move down** change the order, **Delete** removes it, **Watch now** saves and plays the tour
  for you from this station on.

Every button saves what is in the form first. The file `tour.yml` is written at once and applies at once.

## config.yml

```yaml
tour:
  hint-interval-ticks: 30      # how often the key hint is sent again
  fast-factor: 3.0             # speed while W is held
  exit-hold-millis: 600        # how long Shift is held to end the tour
  exit-fly-millis: 900         # the flight home after ending early
  exit-bar-length: 8           # squares in the Shift bar
  look-return-millis: 450      # how fast the mouse offset drifts back during a flight
  talk-start: 0.6              # the guide starts talking after this share of the walk (0 = at once, 1 = on arrival)
  max-fly-distance: 80         # farther than this from the first station (or a wall in between) the camera cuts instead of flying; same on the way back
  look-break-degrees: 4        # turning the mouse this far against the automatic turn freezes the view until the next station
  look-ahead-millis: 700       # objects load for the spot the camera reaches this much later
  camera-view: true            # false = the player's head stays the viewer, only for comparing
  start-forward: 0.0           # start the camera this many blocks in front of the eyes
  type-step-millis: 40         # typing speed, the typewriter text effect
  page-gap-millis: 700         # pause after a page is typed
  title:
    fade-in-ticks: 8
    stay-ticks: 100
    fade-out-ticks: 12
  bubble:
    height: 3.0                # above the guide's feet
    tail-offset: 1             # vertical offset of the pointer under the bubble in font pixels (scaled with the bubble), tune it if the pointer floats or hides
    tail-text: "▼"              # the pointer glyph, drawn in the bubble colour
    scale: 2.0                 # smallest size of the bubble
    scale-per-block: 0.2       # bigger when the camera is far away, size = distance * this
    line-width: 160            # smallest line width in pixels
    max-width: 420             # widest line, the width follows the page so it stays on two lines
    char-width: 5.6            # average pixels per character, used to size the line width
    linger-millis: 3000        # the bubble disappears this long after the last word
    background: "FF16212B"     # RGB hex, always drawn opaque: the untyped rest of the page is set in this colour so the bubble has its final size from the first letter
  npc:
    skin: "MHF_Steve"          # a name, mineskin:<id> or url:<png>, like an NPC skin
  sounds:
    word: "block.note_block.hat 0.3 1.9"   # a soft plop for every word, empty = off
```

Hints and messages are in `messages.yml` under `tour:` (`tour.chat` is the format of the chat lines), the labels of the editor in `tour.editor` and `dialog.button`. The typing is the
`TYPEWRITER` text effect of the plugin, see [Animations and text effects](animations.md).

## Files

| File | Content |
|---|---|
| `tour.yml` | Stations and trigger options, edited by hand or in the editor |
| `tour-seen.yml` | UUIDs of players who have seen it. Delete a line, or use `/tour reset <player>`, to show it again |

## Limits

- One tour per server and world. Several tours would need several `tour.yml` files.
- The camera moves in a straight line between points and does not avoid blocks; put the camera points in open air.
- The guide walks in straight lines between its points, no path finding. Put its points on the floor and use `via` points
  where trees or houses are in the way.
- The guide is a plain player NPC with a skin. It walks with the client's normal walking animation and does not use the rig
  emotes.
