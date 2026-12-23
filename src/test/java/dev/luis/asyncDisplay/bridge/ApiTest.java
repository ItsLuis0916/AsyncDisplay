package dev.luis.asyncDisplay.bridge;

import dev.luis.asyncDisplay.api.Display;
import dev.luis.asyncDisplay.api.DisplayException;
import dev.luis.asyncDisplay.api.DisplayKind;
import dev.luis.asyncDisplay.api.event.ObjectChangeEvent;
import dev.luis.asyncDisplay.api.event.ObjectClickEvent;
import dev.luis.asyncDisplay.api.event.ObjectCreateEvent;
import dev.luis.asyncDisplay.api.event.ObjectLookEvent;
import dev.luis.asyncDisplay.api.event.ObjectNearEvent;
import dev.luis.asyncDisplay.life.Target;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.render.ApiHooks;
import dev.luis.asyncDisplay.render.Viewer;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.Location;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiTest {

    @TempDir
    Path root;

    @AfterEach
    void clean() {
        ApiHooks.reset();
    }

    private static String hologram(String line) {
        YamlConfiguration config = new YamlConfiguration();
        config.set("id", "id-" + line);
        config.set("type", "HOLOGRAM");
        config.set("content", "TEXT");
        new Position("world", 1.0D, 64.0D, 2.0D, 0.0F, 0.0F).write(config);
        config.set("text", List.of(line));
        return config.saveToString();
    }

    private static final DisplayView.Actions NONE = new DisplayView.Actions() {
        @Override
        public CompletableFuture<Display> edit(String name, Consumer<dev.luis.asyncDisplay.api.Changes> changes) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> delete(String name) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void watch(String name, double near, double look) {
        }
    };

    @Test
    void temporaryObjectsStayInMemory() throws IOException {
        ObjectStore store = new ObjectStore(root, 10);
        List<String> seen = new ArrayList<>();
        store.listen((before, after) -> seen.add((before == null ? "-" : before.config().getStringList("text").get(0))
                + ">" + (after == null ? "-" : after.config().getStringList("text").get(0))));

        assertEquals(ObjectStore.Result.OK, store.putTemporary("tp_crate", hologram("one")));
        assertTrue(store.temporary("tp_crate"));
        assertNotNull(store.get("tp_crate"));
        assertTrue(store.all().stream().anyMatch(object -> object.name().equals("tp_crate")));
        assertFalse(Files.exists(root.resolve("objects").resolve("tp_crate.yml")));
        assertEquals(0, store.undoSize());

        store.scan();
        assertNotNull(store.get("tp_crate"));
        assertEquals(ObjectStore.Result.CONFLICT, store.put("tp_crate", hologram("disk")));
        assertEquals(ObjectStore.Result.MISSING, store.delete("tp_crate"));
        assertNotNull(store.get("tp_crate"));

        assertEquals(ObjectStore.Result.OK, store.putTemporary("tp_crate", hologram("two")));
        assertEquals(ObjectStore.Result.OK, store.removeTemporary("tp_crate"));
        assertNull(store.get("tp_crate"));
        assertEquals(ObjectStore.Result.MISSING, store.removeTemporary("tp_crate"));
        assertEquals(List.of("->one", "one>two", "two>-"), seen);
    }

    @Test
    void temporaryNamesNeverShadowSavedObjects() throws IOException {
        ObjectStore store = new ObjectStore(root, 10);
        assertEquals(ObjectStore.Result.OK, store.put("saved", hologram("disk")));
        assertEquals(ObjectStore.Result.CONFLICT, store.putTemporary("saved", hologram("ram")));
        assertEquals(ObjectStore.Result.INVALID, store.putTemporary("Bad Name", hologram("ram")));
        assertEquals(ObjectStore.Result.INVALID, store.putTemporary("tp_x", "type: SOMETHING"));

        Files.writeString(root.resolve("objects").resolve("tp_late.yml"), hologram("file"));
        assertEquals(ObjectStore.Result.CONFLICT, store.putTemporary("tp_late", hologram("ram")));
    }

    @Test
    void storeReportsFileChanges() throws IOException {
        ObjectStore store = new ObjectStore(root, 10);
        List<String> seen = new ArrayList<>();
        store.listen((before, after) -> seen.add((before == null ? "create" : after == null ? "delete" : "change")));
        Files.writeString(root.resolve("objects").resolve("watched.yml"), hologram("a"));
        store.scan();
        store.put("watched", hologram("b"));
        store.delete("watched");
        assertEquals(List.of("create", "change", "delete"), seen);
    }

    @Test
    void changesWriteTheObjectFile() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("type", "HOLOGRAM");
        DisplayObject npc;
        try {
            YamlConfiguration carrier = new YamlConfiguration();
            carrier.set("type", "NPC");
                new Position("world", 10.0D, 70.0D, 10.0D, 45.0F, 0.0F).write(carrier);
            npc = DisplayObject.parse("crate_npc", carrier.saveToString());
        } catch (InvalidConfigurationException exception) {
            throw new IllegalStateException(exception);
        }
        ChangeSet changes = new ChangeSet(config, name -> name.equals("crate_npc") ? npc : null);
        changes.text("<gold>Crate", "<gray>Click")
                .style("scale", 1.5D)
                .skin(" Notch ")
                .reactions(List.of(Map.of("trigger", "NEAR", "effect", "POP")))
                .set("style.billboard", "FIXED")
                .attachTo("Crate_NPC", 2.25D);

        assertEquals(List.of("<gold>Crate", "<gray>Click"), config.getStringList("text"));
        assertEquals(1.5D, config.getDouble("style.scale"));
        assertEquals("FIXED", config.getString("style.billboard"));
        assertEquals("Notch", config.getString("skin"));
        assertEquals("NEAR", config.getMapList("reactions").get(0).get("trigger"));
        assertEquals("crate_npc", config.getString("attach.to"));
        assertEquals(2.25D, config.getDouble("attach.offset.y"));
        assertEquals(72.25D, config.getDouble("position.y"));
        assertFalse(config.contains("group"));

        changes.skin("").reactions(List.of()).set("style.scale", null);
        assertFalse(config.contains("skin"));
        assertFalse(config.contains("reactions"));
        assertFalse(config.contains("style.scale"));
        changes.attachTo(null, 0.0D);
        assertFalse(config.contains("attach"));
    }

    @Test
    void changesRefuseIdentityAndBadValues() {
        ChangeSet changes = new ChangeSet(new YamlConfiguration(), name -> null);
        assertEquals(DisplayException.Reason.INVALID_VALUE,
                assertThrows(DisplayException.class, () -> changes.set("type", "NPC")).reason());
        assertThrows(DisplayException.class, () -> changes.set("id", "x"));
        assertThrows(DisplayException.class, () -> changes.style(" ", 1));
        assertThrows(DisplayException.class, () -> changes.location(new Location(null, 0, 0, 0)));
        assertThrows(DisplayException.class, () -> changes.location(null));
    }

    @Test
    void viewReadsTheSnapshot() throws InvalidConfigurationException {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new java.io.StringReader(hologram("hi")));
        config.set("group", "lobby");
        config.set("style.scale", 2.0D);
        config.set("reactions", List.of(Map.of("trigger", "CLICK", "effect", "POP")));
        DisplayView view = new DisplayView(DisplayObject.parse("lobby_title", config.saveToString()), true, NONE);
        assertEquals("lobby_title", view.name());
        assertEquals(DisplayKind.HOLOGRAM, view.kind());
        assertTrue(view.temporary());
        assertEquals("world", view.world());
        assertEquals(List.of("hi"), view.text());
        assertEquals("", view.skin());
        assertEquals(2.0D, view.get("style.scale"));
        assertEquals(Map.of("scale", 2.0D), view.get("style"));
        assertNull(view.get("nothing"));
        assertEquals("CLICK", view.reactions().get(0).get("trigger"));
        assertTrue(view.viewers().isEmpty());

        UUID only = UUID.randomUUID();
        view.viewers(Set.of(only)).clickable(true);
        assertEquals(Set.of(only), view.viewers().orElseThrow());
        assertTrue(ApiHooks.sees(only, "lobby_title"));
        assertFalse(ApiHooks.sees(UUID.randomUUID(), "lobby_title"));
        assertTrue(ApiHooks.clickable("lobby_title"));
        view.viewers(null);
        assertTrue(ApiHooks.sees(UUID.randomUUID(), "lobby_title"));
    }

    @Test
    void sensorFlagsNearWithHysteresisAndLook() {
        Target target = new Target(null, new BoundingBox(-0.5D, -0.5D, 3.0D, 0.5D, 0.5D, 4.0D), 32.0F);
        Sensor.Watch watch = new Sensor.Watch(4.0D, 5.0D);
        Sensor.Ranges ranges = new Sensor.Ranges(1.0D, 0.15D);

        assertEquals(Sensor.NEAR | Sensor.LOOK, Sensor.flags(0, new Location(null, 0, 0, 0, 0, 0), 100, target,
                watch, ranges));
        assertEquals(Sensor.NEAR, Sensor.flags(0, new Location(null, 0, 0, 0, 180, 0), 100, target, watch, ranges));
        assertEquals(Sensor.NEAR, Sensor.flags(0, new Location(null, 0, 0, 0, 0, 0), 2.0D, target, watch, ranges));
        assertEquals(0, Sensor.flags(0, new Location(null, 0, 0, -1.5D, 180, 0), 100, target, watch, ranges));
        assertEquals(Sensor.NEAR, Sensor.flags(Sensor.NEAR, new Location(null, 0, 0, -1.5D, 180, 0), 100, target,
                watch, ranges));
        assertEquals(0, Sensor.flags(Sensor.NEAR, new Location(null, 0, 0, -2.5D, 180, 0), 100, target, watch,
                ranges));
    }

    @Test
    void sensorFiresEdgesOnlyForWatchedAndAllowedViewers() {
        List<String> fired = new ArrayList<>();
        Sensor sensor = new Sensor(() -> new Sensor.Ranges(0.0D, 0.0D),
                (viewer, name, changed, now) -> fired.add(name + ":" + changed + ":" + now));
        Target target = new Target(null, new BoundingBox(-0.5D, 0.0D, 2.0D, 0.5D, 1.0D, 3.0D), 32.0F);
        UUID uuid = UUID.randomUUID();
        Map<UUID, Viewer> online = new HashMap<>();
        online.put(uuid, new Viewer(null, new Location(null, 0, 0.5D, 0, 180, 0), false));

        sensor.after(online, name -> target);
        assertTrue(fired.isEmpty());

        sensor.watch("crate", 3.0D, 0.0D);
        sensor.after(online, name -> target);
        sensor.after(online, name -> target);
        assertEquals(List.of("crate:1:1"), fired);

        ApiHooks.audience("crate", Set.of());
        sensor.after(online, name -> target);
        assertEquals(List.of("crate:1:1", "crate:1:0"), fired);

        ApiHooks.audience("crate", null);
        sensor.after(online, name -> target);
        sensor.after(online, name -> null);
        assertEquals(List.of("crate:1:1", "crate:1:0", "crate:1:1", "crate:1:0"), fired);

        sensor.watch("crate", 0.0D, 0.0D);
        assertNull(sensor.watching("crate"));
        sensor.watch("crate", Double.NaN, 2.0D);
        assertEquals(new Sensor.Watch(0.0D, 2.0D), sensor.watching("crate"));
    }

    @Test
    void storeResultsMapToReasons() {
        assertEquals(DisplayException.Reason.CONFLICT, ApiBridge.failure(ObjectStore.Result.CONFLICT, "a").reason());
        assertEquals(DisplayException.Reason.MISSING, ApiBridge.failure(ObjectStore.Result.MISSING, "a").reason());
        assertEquals(DisplayException.Reason.INVALID_VALUE,
                ApiBridge.failure(ObjectStore.Result.REJECTED, "a").reason());
        assertEquals(DisplayException.Reason.FAILED, ApiBridge.failure(ObjectStore.Result.FAILED, "a").reason());
        assertEquals("a", ApiBridge.failure(ObjectStore.Result.FAILED, "a").detail());
    }

    @Test
    void eventsCarryTheirThreadAndCancelState() throws InvalidConfigurationException {
        DisplayView view = new DisplayView(DisplayObject.parse("e", hologram("x")), false, NONE);
        assertTrue(new ObjectCreateEvent(view).isAsynchronous());
        ObjectChangeEvent change = new ObjectChangeEvent(view, view);
        assertTrue(change.isAsynchronous());
        assertEquals(view, change.getBefore());
        ObjectClickEvent click = new ObjectClickEvent(null, view, false);
        assertFalse(click.isAsynchronous());
        assertTrue(click.isRightClick());
        click.setCancelled(true);
        assertTrue(click.isCancelled());
        assertTrue(new ObjectNearEvent(null, view, true).isEntered());
        assertFalse(new ObjectLookEvent(null, view, false).isLooking());
        assertNotNull(ObjectClickEvent.getHandlerList());
    }

    @Test
    void recreatedNameIsNotLeftHidden() throws IOException {
        ObjectStore store = new ObjectStore(root, 10);
        store.listen((before, after) -> ApiBridge.unhide(store, before, after));
        ApiHooks.audience("again", Set.of());
        assertEquals(ObjectStore.Result.OK, store.put("again", hologram("a")));
        assertNull(ApiHooks.audience("again"));
        ApiHooks.audience("own", Set.of());
        assertEquals(ObjectStore.Result.OK, store.putTemporary("own", hologram("b")));
        assertEquals(Set.of(), ApiHooks.audience("own"));
        ApiHooks.reset();
    }
}
