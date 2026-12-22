# Developer API

Other plugins can create, read, change and delete holograms, NPCs and models in code, show objects to single players
only, and listen for clicks, looks and players walking up. Everything lives in the package
`dev.luis.asyncDisplay.api`; nothing else in the jar is meant to be used from outside and may change at any time.

## Adding the dependency

AsyncDisplay is not published to a public repository. Install the jar into your local Maven repository once:

```
mvn install:install-file -Dfile=AsyncDisplay-1.0.0.jar -DgroupId=dev.luis -DartifactId=AsyncDisplay -Dversion=1.0.0 -Dpackaging=jar
```

**Maven**

```xml
<dependency>
    <groupId>dev.luis</groupId>
    <artifactId>AsyncDisplay</artifactId>
    <version>1.0.0</version>
    <scope>provided</scope>
</dependency>
```

**Gradle (Kotlin DSL)**

```kotlin
repositories { mavenLocal() }
dependencies { compileOnly("dev.luis:AsyncDisplay:1.0.0") }
```

Never shade AsyncDisplay into your jar. In your `plugin.yml`:

```yaml
depend: [ AsyncDisplay ]
```

Use `softdepend` instead if your plugin should also run without it, and only touch the API after checking
`getServer().getPluginManager().isPluginEnabled("AsyncDisplay")`.

## Getting the API

```java
AsyncDisplayAPI api = AsyncDisplayAPI.get();
```

`get()` reads it from Bukkit's `ServicesManager`, so
`getServer().getServicesManager().load(AsyncDisplayAPI.class)` works too. It throws `IllegalStateException` while
AsyncDisplay is not enabled.

## Objects

| Method | What it does |
|---|---|
| `api.find(name)` | A snapshot of one object, saved or temporary, as `Optional<Display>` |
| `api.all()` | Snapshots of every loaded object |
| `api.create(kind, name, location, setup)` | A saved object in `objects/<name>.yml`, exactly like one made in the editor |
| `api.createTemporary(owner, kind, name, location, viewers, setup)` | An object that lives in memory only |
| `display.edit(changes)` | Changes the object in one step |
| `display.delete()` | Removes it; saved objects go to `trash/`, and saved objects attached to a saved one are [detached and stay in place](objects.md#attach-and-link) |

`kind` is `DisplayKind.HOLOGRAM`, `NPC` or `MODEL` (a model also needs `set("model", "<name>")`). Names are
lowercase letters, digits, `_` and `-`, at most 48 characters, and are shared by saved and temporary objects.

A `Display` is a snapshot: `text()`, `location()`, `skin()`, `reactions()` and `get("style.scale")` show the
object at the moment the snapshot was taken. Call `api.find(name)` again for the current state.

### Changes

`setup` and `edit` receive a `Changes` object. Every value is checked like in the editor before anything is written.

| Method | Writes |
|---|---|
| `text(lines...)` | `text`: MiniMessage lines, placeholders and `<sprite:...>` work as usual |
| `location(location)` | `position`; an NPC walk path moves along |
| `style(key, value)` | `style.<key>`, e.g. `scale`, `billboard`, `background`, `view-distance` |
| `skin(skin)` | `skin`: a player name, `viewer`, a skin image URL or a placeholder |
| `reactions(list)` | `reactions`, every entry a map as in [Reactions and templates](reactions.md) |
| `attachTo(target, height)` | The hologram follows an NPC or model, `height` blocks above it |
| `set(path, value)` | Any key from [Objects](objects.md); `null` removes it. `type` and `id` cannot change |

### Saved and temporary objects

|  | Saved (`create`) | Temporary (`createTemporary`) |
|---|---|---|
| Written to disk | yes, `objects/<name>.yml` | never |
| After a restart | still there | gone |
| In-game undo | each create, edit and delete is one undo step | not part of the undo history |
| Editor | can be edited like any other object | listed, but every save is refused |
| Result | `CompletableFuture`, completed on AsyncDisplay's file thread | returned right away |
| Cleanup | you delete it | removed when the `owner` plugin disables |

Use temporary objects for anything short-lived: a crate opening, a reward popup, a per-player quest marker.
The undo history is shared by everyone, so an admin's `/display undo` right after your plugin saved an object takes
that save back.

### Runtime settings

These are never saved. They belong to the object name, so they also work on saved objects, and they are cleared
when the object is deleted.

| Method | Effect |
|---|---|
| `display.viewers(uuids)` | Only these players see the object; `null` shows it to everyone again |
| `display.clickable(true)` | Gives a hologram a hit box so `ObjectClickEvent` fires for it; NPCs and models are clickable anyway, and on them it lets attached labels count as a click on the carrier |
| `display.watch(near, look)` | Turns on `ObjectNearEvent` within `near` blocks and `ObjectLookEvent` within `look` blocks; `0` turns one off |

A hologram attached to an NPC is hidden from everyone the NPC is hidden from. A label on a temporary NPC or model
always counts as a click on its carrier; on a saved one it does when the carrier has click reactions or after
`clickable(true)` on the carrier.

### Errors

Failures are a `DisplayException` with a `reason()`: `BAD_NAME`, `EXISTS`, `MISSING`, `INVALID_VALUE` (`detail()` is
the rejected `key=value`), `CONFLICT` (the file was changed or broken on disk, or a temporary object was edited as a
saved one) or `FAILED` (disk error, or AsyncDisplay is shutting down). Futures complete exceptionally with it;
`createTemporary` throws it.

## Events

| Event | Fired | Thread | Cancellable |
|---|---|---|---|
| `ObjectClickEvent` | A player left- or right-clicks an object | the player's region thread | yes |
| `ObjectLookEvent` | A player starts or stops looking at a watched object | the player's region thread | no |
| `ObjectNearEvent` | A player comes within range of a watched object or leaves it | the player's region thread | no |
| `ObjectCreateEvent` | An object was created: API, editor, import, a new file | AsyncDisplay's file thread, async | no |
| `ObjectChangeEvent` | An object changed: API, editor, undo, an edited file | AsyncDisplay's file thread, async | no |
| `ObjectDeleteEvent` | An object was removed | AsyncDisplay's file thread, async | no |

- Cancelling `ObjectClickEvent` stops everything AsyncDisplay would do for that click: click actions, click
  reactions, page turns and sitting down. `isLeftClick()` / `isRightClick()` tell the button. A click on a hologram
  linked to an NPC or model counts as a click on that NPC or model, like in game.
- `ObjectLookEvent.isLooking()` and `ObjectNearEvent.isEntered()` are `true` when it starts and `false` when it ends.
  They only fire for objects you called `watch` on, and respect `viewers`: a player who cannot see the object is never
  near it. Leaving uses the hysteresis of `life.near.hysteresis` and `life.look.hold-padding`.
- Create, change and delete fire after the change has happened, for every source. `ObjectChangeEvent.getBefore()` is
  the old state, `ObjectDeleteEvent.getDisplay()` the last one.
- An event without any listener costs nothing; AsyncDisplay does not even build the snapshot.

## Thread rules

| What | Where it may run |
|---|---|
| `AsyncDisplayAPI.get`, `find`, `all`, every `Display` getter | any thread |
| `create`, `edit` and `delete` of saved objects | any thread; the work and the future's callbacks run on AsyncDisplay's file thread |
| `createTemporary`, `edit` and `delete` of temporary objects | any thread; applied before the method returns |
| `viewers`, `clickable`, `watch` | any thread; take effect from the next render tick |
| Your click, look and near listeners | the clicking or watching player's region thread (the main thread on Paper), so the player may be used directly |
| Your create, change and delete listeners | AsyncDisplay's file thread: do not touch the world or players there, hop over with `Bukkit.getRegionScheduler()`, `getGlobalRegionScheduler()` or `player.getScheduler()` |

Callbacks of a saved-object future (`thenAccept`, `whenComplete`) also run on the file thread, so the same rule
applies: schedule onto the right region before touching a block, entity or player. Keep work there short, every save
of every object waits behind it.

## Examples

### A crate opening only the opener sees

```java
public void open(Player player, Location crate) {
    AsyncDisplayAPI api = AsyncDisplayAPI.get();
    String name = "crate_" + player.getUniqueId().toString().substring(0, 8);
    Display reward = api.createTemporary(this, DisplayKind.HOLOGRAM, name, crate.clone().add(0.5, 1.5, 0.5),
            Set.of(player.getUniqueId()),
            changes -> changes.text("<gradient:#FFD400:#FF8A00>Legendary key</gradient>")
                    .style("scale", 1.4)
                    .reactions(List.of(Map.of("trigger", "IDLE", "effect", "BOB"))));
    player.getScheduler().runDelayed(this, task -> reward.delete(), null, 60L);
}
```

### An NPC that opens your shop

```java
@Override
public void onEnable() {
    AsyncDisplayAPI api = AsyncDisplayAPI.get();
    if (api.find("shop_npc").isEmpty()) {
        Location at = new Location(getServer().getWorld("world"), 0.5, 64, 10.5, 180, 0);
        api.create(DisplayKind.NPC, "shop_npc", at, changes -> changes.skin("Notch"))
                .exceptionally(error -> {
                    getLogger().warning(error.getMessage());
                    return null;
                });
    }
    getServer().getPluginManager().registerEvents(this, this);
}

@EventHandler
public void onClick(ObjectClickEvent event) {
    if (!event.getDisplay().name().equals("shop_npc") || !event.isRightClick()) return;
    event.setCancelled(true);
    openShop(event.getPlayer());
}
```

### A greeting when players walk up

```java
AsyncDisplayAPI.get().find("spawn_guide").ifPresent(guide -> guide.watch(4.0, 0.0));

@EventHandler
public void onNear(ObjectNearEvent event) {
    if (event.isEntered() && event.getDisplay().name().equals("spawn_guide")) {
        event.getPlayer().sendMessage(Component.text("Welcome!"));
    }
}
```

### Changing text from a timer

```java
AsyncDisplayAPI.get().find("event_board").ifPresent(board ->
        board.edit(changes -> changes.text("<yellow>Next event in " + minutes + " min")));
```

Every edit of a saved object writes its file and adds an undo step. For text that changes every few seconds use a
temporary object, or a placeholder in a saved one (see [Text and MiniMessage](text.md)).

### Following changes made in the editor

```java
@EventHandler
public void onChange(ObjectChangeEvent event) {
    String name = event.getDisplay().name();
    List<String> text = event.getDisplay().text();
    getServer().getGlobalRegionScheduler().run(this, task -> refreshCache(name, text));
}
```
