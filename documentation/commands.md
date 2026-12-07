# Commands

`/display` (alias `/ad`) is the main command. `/npc` and `/hologram` are shortcuts into the editor, see below. All need
`asyncdisplay.admin`, see [Permissions](permissions.md).
From the console and RCON, `/display` waits for the change to finish before it returns, so the answer is part of the
command output (at most `commands.console-wait-millis`, 1500).

| Command | Description | Console |
|---|---|---|
| `/display` | Object list dialog (help text on console) | yes |
| `/npc [name]` | Open the NPC list, or the editor of one NPC (Tab completes NPC names) | no |
| `/hologram [name]` | Open the hologram list, or the editor of one hologram (Tab completes hologram names) | no |
| `/display create` | Create dialog | no |
| `/display copy <from> <to...> [reactions\|style\|all]` | Copy the reactions, the style or both of one object to others (default `all`) | yes |
| `/npc create [name]` | Build a whole spawn NPC with its hologram, see [Spawn NPC](editor.md#spawn-npc) | no |
| `/display create <name> [text\|item\|block]` | Create a hologram | no |
| `/display create <name> npc [entity]` | Create an NPC | no |
| `/display create <name> menu` | Create a [menu](menus.md) with a starter page | no |
| `/display edit [name]` | Open the object's dialog; without a name the object you look at, else the nearest one (`dialog.edit-radius`) | no |
| `/display list [all\|holograms\|npcs\|models] [search] [page]` | List objects. The search works like in the dialog, `group:<name>` lists one group | yes |
| `/display search <text>` | Same as `/display list all <text>` | yes |
| `/display select [name\|group:<name>\|clear]` | Without an argument opens the selection. A name selects or unselects it, `group:<name>` adds a whole group, `clear` empties the selection, see [Edit together](editor.md#edit-several-objects-together) | no |
| `/display stats [name]` | Without a name the most seen objects of the last 7 days, with a name its numbers for today, 7 days and in total, see [Statistics](statistics.md) | yes |
| `/display group-visible <group> [on\|off\|schedule ...]` | Show or hide a whole group, or only at set dates, weekdays and hours, see [Show a group only at set times](editor.md#show-a-group-only-at-set-times) | yes |
| `/display group <name> [group\|none]` | Put an object into a group, `none` takes it out, without a group it tells the current one. Attached objects follow | yes |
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
| `/display pack export <group\|selection> [name]` | Save a group or your selection as a `.zip` in `packs/`, see [Packs](packs.md) | yes (groups) |
| `/display pack import <file> [here\|original]` | Place a pack where you stand, turned with your view or as saved; one undo step | no |
| `/display pack list` | List the packs in `packs/` | yes |
| `/display capture [radius] [name]` | Capture display entities into a model | no |
| `/display editor` | Editor mode on or off | no |
| `/display undo` | Undo your own last change (each player, the console and the API have their own history) | yes |
| `/display reload` | Reload the plugin | yes |
| `/display debug` | Show runtime statistics | yes |
| `/display debug perf [seconds] [jfr]` | Measure for a while: main and render thread time and allocations per tick, packets and bytes per player, placeholder calls. `jfr` also writes a Java Flight Recording to `debug.perf-recording-file` | yes |

`/display copy` takes one source and any number of targets; the last word is the part when it is `reactions`, `style` or
`all`. All targets change in one undo step, see [Copy to...](editor.md#copy-to). Names complete with Tab.

Object names use `a-z`, `0-9`, `_` and `-`, up to 48 characters, group names the same up to 32. `/display set` is described under
[Setting values by command](objects.md#setting-values-by-command).

## `/npc` and `/hologram`

`/npc create [name]` starts the [Spawn NPC](editor.md#spawn-npc) dialog.

`/npc` and `/hologram` open the object list filtered to NPCs or holograms. With a name they open the editor of that
object; an unknown name, or an object of the other type, answers with a message. Console cannot use them. Switch them
with `commands.npc` and `commands.hologram` in `config.yml` (default `true`, a restart applies it). When FancyNpcs or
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
