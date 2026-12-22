# Commands

`/display` (alias `/ad`) is the main command. `/npc` and `/hologram` are shortcuts into the editor, see below. All need
`asyncdisplay.admin`, see [Permissions](permissions.md).
From the console and RCON, `/display` waits for the change to finish before it returns, so the answer is part of the
command output (at most `commands.console-wait-millis`, 1500). `/display reload` is the exception: it runs beside the
server tick and prints its result to the console.

| Command | Description | Console |
|---|---|---|
| `/display` | Object list dialog (help text on console) | yes |
| `/npc [name]` | Open the NPC list, or the editor of one NPC (Tab completes NPC names) | no |
| `/hologram [name]` | Open the hologram list, or the editor of one hologram (Tab completes hologram names) | no |
| `/display create` | Create dialog | no |
| `/display copy <from> <to...> [reactions\|style\|all]` | Copy the reactions, the style or both of one object to others (default `all`) | yes |
| `/npc create [name]` | Create an NPC in front of you; without a name the create dialog opens | no |
| `/display create <name> [text\|item\|block\|image]` | Create a hologram | no |
| `/display create <name> npc [entity]` | Create an NPC | no |
| `/display create <name> menu` | Create a [menu](menus.md) with a starter page | no |
| `/display edit [name]` | Open the object's dialog; without a name the object you look at, else the nearest one (`dialog.edit-radius`) | no |
| `/display list [all\|holograms\|npcs\|models] [search] [page]` | List objects. The search works like in the dialog | yes |
| `/display search <text>` | Same as `/display list all <text>` | yes |
| `/display delete <name>` | Move an object to the trash; objects attached to it stay where they are | yes |
| `/display clone <name> [new name]` | Duplicate an object | yes |
| `/display movehere <name>` | Move an object in front of you | no |
| `/display tp <name>` | Teleport to an object | no |
| `/display center <name>` | Centre on its block | yes |
| `/display grab <name>` | Grab with the Move tool (turns editor mode on) | no |
| `/display set <name> <key> [value]` | Change or remove a setting | yes |
| `/display play <name>` | Animated hologram: skip to the next transition. Model: play its animation | yes |
| `/display path <name> add [pause ms]` | Add a waypoint at your position | no |
| `/display path <name> record` | Toggle waypoint recording (turns editor mode on) | no |
| `/display path <name> remove [number]` | Remove a waypoint (default: last) | yes |
| `/display path <name> clear` | Remove all waypoints | yes |
| `/display emote <name> <emote> [player]` | Play an NPC emote or a chain `a>b`, see [Emotes](emotes.md) | yes |
| `/display template list` | List templates | yes |
| `/display template save <template> <object>` | Save an object's reactions as a template | yes |
| `/display template apply <template> <object>` | Add a template to an object | yes |
| `/display template delete <template>` | Delete your own template | yes |
| `/display seat add [x y z] [yaw]` | Make stairs or a bottom slab sittable | no |
| `/display seat remove [x y z]` | Remove a block seat | no |
| `/display seat sit <player> <object[#n]>` | Seat a player | yes |
| `/display seat stand [player]` | Stand a player up | yes |
| `/display import <id\|file> [name]` | Import a model | no |
| `/display import fancy [--dry]` | Import Fancy plugins and AsyncHoloAnim | yes |
| `/display capture [radius] [name]` | Capture display entities into a model | no |
| `/display editor` | Editor mode on or off | no |
| `/display undo` | Undo your own last change (each player, the console and the API have their own history) | yes |
| `/display reload` | Reload the plugin | yes |
| `/display debug` | Show runtime statistics | yes |
| `/display debug cost [radius]` | What the objects around you cost your client, most expensive first, see [Finding FPS lag](performance.md#finding-fps-lag) | no |
| `/display debug cost <player> [radius]` | The same for another player | yes |
| `/display debug hide [name\|all\|type:text\|type:item\|type:npc\|type:menu\|type:model\|effects]` | Hide objects for yourself only; without a target it lists what is hidden | no |
| `/display debug show [target]` | Show it again; without a target everything | no |
| `/display debug perf [seconds] [jfr]` | Measure for a while: main and render thread time and allocations per tick, packets and bytes per player, placeholder calls. `jfr` also writes a Java Flight Recording to `debug.perf-recording-file` | yes |

`/display copy` takes one source and any number of targets; the last word is the part when it is `reactions`, `style` or
`all`. All targets change in one undo step, see [Copy to...](editor.md#copy-to). Names complete with Tab.

Object names use `a-z`, `0-9`, `_` and `-`, up to 48 characters. `/display set` is described under
[Setting values by command](objects.md#setting-values-by-command).

## `/tour`

The [welcome tour](tour.md). `/tour` needs `asyncdisplay.tour` (default: everyone), the admin forms need
`asyncdisplay.admin`.

| Command | Description | Console |
|---|---|---|
| `/tour` | Start the tour for yourself (needs `enabled: true` in `tour.yml`) | no |
| `/tour skip` | End your tour, the camera glides home | no |
| `/tour start <player>` | Start it for a player, also when it is switched off | yes |
| `/tour reset <player>` | The player sees the first-join tour again | yes |
| `/display tour` | Open the tour editor page | no |

## `/npc` and `/hologram`

`/npc create <name>` creates a plain NPC in front of you, like `/display create <name> npc`.

`/npc` and `/hologram` open the object list filtered to NPCs or holograms. With a name they open the editor of that
object; an unknown name, or an object of the other type, answers with a message. Console cannot use them. Switch them
with `commands.npc` and `commands.hologram` in `config.yml` (default `true`, `/display reload` applies it). When FancyNpcs or
FancyHolograms already registered the label, that plugin keeps it and AsyncDisplay's command is
`/asyncdisplay:npc` and `/asyncdisplay:hologram`.

## Walk paths

An NPC walks along `path.points` (`x y z pause-ms` per waypoint) at `path.speed` blocks per second in `path.mode`
`LOOP` or `BOUNCE`. Build a path by standing at each point and running `/display path <npc> add 2000`, or with
`/display path <npc> record` and a left click with an editor tool at each spot.

```yaml
path:
  mode: LOOP
  speed: 2.0
  points:
    - "10.5 64.0 10.5 2000"
    - "14.5 64.0 10.5 0"
```
