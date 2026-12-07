# Statistics

AsyncDisplay counts how often players look at and click each object, so you can see which NPCs and holograms get
attention. An NPC or model and the holograms linked to it count as one object.

## What is counted

| Number | Counts |
|---|---|
| Looks | Each time a player starts looking at the object (within `stats.look-range`). Looking away and back counts again. |
| Clicks | Each left or right click on the object, also when it has no click action. A click counts on its own, so an object can have more clicks than looks. |
| Players | Different players who looked at or clicked it |

Every number is shown for today, the last 7 days and in total. Days follow the server time zone. Players in the
editor are not counted, so setting things up does not inflate the numbers.

## Where to see it

- **Statistics** in the main menu lists the most looked at objects of the last 7 days (`stats.top`, 10). The tooltip
  of a row shows the players and the all-time numbers, a click opens the object.
- `/display stats` shows the same list in chat. Click a name for its details.
- `/display stats <name>` shows today, the last 7 days and in total. A linked hologram shows the numbers of its NPC
  or model. Works from the console.
- The first page of an object in the dialog has one line with the last 7 days.

## Files

The numbers are kept in `stats/`, never in the object files, so counting does not touch the undo history or the
folder watcher.

| File | Content |
|---|---|
| `stats/<yyyy-mm-dd>.yml` | One file per day: seen, clicked and the players of that day as short hashes of their UUIDs |
| `stats/total.yml` | Seen and clicked in total, and an estimate of the different players (a fixed 1 KB per object, a few percent off on large numbers) |

Counts are written in the background every `stats.save-seconds` (60), and when the server stops or reloads. Day files
older than `stats.keep-days` (30) are deleted. The numbers of a deleted object stay until a new object gets
that name: it starts at zero. `/display undo` of a delete keeps the old numbers.

## Config

See [stats](config.md#stats). `stats.enabled: false` stops counting and hides the line in the dialog; the files stay.
