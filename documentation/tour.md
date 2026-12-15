# Welcome tour

A short guided tour for new players. On their first join the camera lifts off the player's head, flies over the spawn
station by station and lands exactly where they stood. A guide NPC walks ahead of the camera, stops at every station and
tells its text in a speech bubble that types itself out. Only the player on the tour sees the camera, the guide and the
bubble; everyone else sees nothing, not even the player (the tour player is hidden for them while the tour runs).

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

## Keys

The player sits, so the keys arrive as normal input.

| Key | Effect |
|---|---|
| Mouse | Look around freely. The camera turns by how far the player turned the mouse and drifts back to the station's direction when the next flight starts |
| D | Next station |
| A | Previous station (on the first station: tell it again) |
| W (held) | Faster: flights, the typing and the wait are shortened by `tour.fast-factor` |
| Space | Pause and continue |
| Shift (held) | End the tour. A bar in the action bar fills in `tour.exit-hold-millis` (600 ms); the camera then glides home |

Each key fires once per press and not again within `tour.debounce-millis`. `/tour skip` ends the tour the same way and
always works, also while paused. Chat and commands stay usable the whole time. The hint line in the action bar is
`tour.hint` in `messages.yml`.

## Ending and cleaning up

The camera flies back to the exact spot and direction where the player stood, then the client is given its own view, game
mode, inventory and abilities again. Quit, death, a world change, `/display reload`, plugin disable and a server stop clean up
the same way (camera, seat, guide, bubble, hidden state, invulnerable and invisible flags) without the flight home.
If anything throws during the tour it ends and logs the error; a player never stays in the camera.

## tour.yml

The file in the plugin folder. `/display reload` rereads it. The jar ships a generic three-station sample with
`enabled: false`.

```yaml
enabled: true            # /tour and the first-join trigger only work when true
on-first-join: true
join-delay-ticks: 60     # wait after joining so the client has its chunks
world: world             # the tour only runs in this world, empty = any
stations:
  - name: Spawn
    camera: "0.5 -52 34 180 15"     # x y z yaw pitch, the camera's eye position
    npc: "0.5 -60 14 0"             # x y z yaw, where the guide stands (feet)
    text:                           # one entry per page, typed one after the other
      - "Welcome! I will show you around."
      - "D goes on, A goes back."
    sounds:                         # played when the camera arrives, sound [volume] [pitch]
      - "entity.experience_orb.pickup 0.6 1.2"
    fly-ms: 3500                    # flight to this station (at least 200)
    hold-ms: 4000                   # least time to stay; it also waits until the text is typed
```

| Key | Default | |
|---|---|---|
| `enabled` | `false` | Switches `/tour` and the first-join trigger |
| `on-first-join` | `true` | Run it once for every player not listed in `tour-seen.yml` |
| `join-delay-ticks` | `60` | Delay after the join |
| `world` | empty | World name |
| `stations[].name` | `station-<n>` | Shown in the editor |
| `stations[].camera` | required | `x y z yaw pitch` |
| `stations[].npc` | none | `x y z yaw`. Without it the guide stays where it is |
| `stations[].text` | none | A list of pages or one string. `%placeholders%` and `{player}` work, MiniMessage colours work |
| `stations[].sounds` | none | List of `sound volume pitch` |
| `stations[].fly-ms` | `3500` | Flight time |
| `stations[].hold-ms` | `5000` | Time at the station |

A station without a valid `camera` is skipped and the console says which one and why; an invalid `npc` point only drops the
guide's move for that station. The rest of the tour still runs. Hand-edited files are fine, the editor writes the same
format (comments are not kept when the editor saves).

The flight starts at the player's eye (or wherever the camera is when you press D or A in mid-flight), uses an ease in and
out, and ends at the next station. The guide walks to its point on the same clock, slightly ahead of the camera, and
turns to the direction in `npc`. A speech bubble is a text display above its head, only for the tour player, and its size
grows with the distance to the camera.

## Editor

`/display tour`, or the **Tour** button on the main dialog, opens the Tour page. Esc goes back to the previous dialog.

- Tour on or off, show on first join, seconds after joining, the world.
- One button per station, **Add station here** (camera at your eyes and direction, the guide three blocks in front of
  you), **Watch now**.
- On a station: name, text (one page per line), sounds (one per line, **Choose sound** uses the sound picker), flight
  and stay in seconds. **Camera: my position** takes your eye position and direction, **Guide: stand here** takes your
  feet and your yaw. **Move up** and **Move down** change the order, **Delete** removes it, **Watch now** saves and plays the tour
  for you from this station on.

Every button saves what is in the form first. The file `tour.yml` is written at once and applies at once.

## config.yml

```yaml
tour:
  hint-interval-ticks: 30      # how often the key hint is sent again
  fast-factor: 3.0             # speed while W is held
  debounce-millis: 250         # a key fires once per press, at most every 250 ms
  exit-hold-millis: 600        # how long Shift is held to end the tour
  exit-fly-millis: 900         # the flight home after ending early
  exit-bar-length: 8           # squares in the Shift bar
  look-return-millis: 450      # how fast the mouse offset drifts back during a flight
  start-forward: 0.0           # start the camera this many blocks in front of the eyes
  type-step-millis: 45         # typing speed, the typewriter text effect
  page-gap-millis: 900         # pause after a page is typed
  bubble:
    height: 2.45               # above the guide's feet
    scale: 1.5                 # smallest size of the bubble
    scale-per-block: 0.15      # bigger when the camera is far away, size = distance * this
    line-width: 220
    background: "B0101820"     # ARGB hex
  npc:
    skin: "MHF_Steve"          # a name, mineskin:<id> or url:<png>, like an NPC skin
  sounds:
    word: "block.note_block.hat 0.3 1.9"   # a soft plop for every word, empty = off
```

Hints and messages are in `messages.yml` under `tour:`, the labels of the editor in `tour.editor` and `dialog.button`. The typing is the
`TYPEWRITER` text effect of the plugin, see [Animations and text effects](animations.md).

## Files

| File | Content |
|---|---|
| `tour.yml` | Stations and trigger options, edited by hand or in the editor |
| `tour-seen.yml` | UUIDs of players who have seen it. Delete a line, or use `/tour reset <player>`, to show it again |

## Limits

- One tour per server and world. Several tours would need several `tour.yml` files.
- The camera moves in a straight line between points and does not avoid blocks; put the camera points in open air.
- The guide walks in a straight line too, no path finding. Put its points on the floor and keep the way clear.
- The guide is a plain player NPC with a skin. It does not use the rig emotes yet.
