package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.dialog.Replies;
import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.interact.LookHint;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.PackFile;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.store.UndoStack;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaveFourTest {

    private static final String NL = "\n";

    private static Player player(UUID uuid) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "hashCode" -> uuid.hashCode();
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }

    @Test
    void dialogStepsLandOnThePlayersOwnHistory() {
        UUID uuid = UUID.randomUUID();
        Replies replies = new Replies(player(uuid));
        assertTrue(replies.sender() instanceof Player);
        assertEquals(uuid.toString(), ObjectService.source(replies.sender()));
        replies.sender().sendMessage(Component.text("saved"));
        assertEquals("saved", replies.last(""));
    }

    @Test
    void undoSkipsStepsWithNothingLeftToTakeBack(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        String me = "player-a";
        Map<String, String> imported = new LinkedHashMap<>();
        imported.put("a", "type: HOLOGRAM\n");
        imported.put("b", "type: HOLOGRAM\n");
        store.putAll(me, imported);
        store.put(me, "c", "type: HOLOGRAM\n");
        Map<String, String> gone = new LinkedHashMap<>();
        gone.put("a", null);
        gone.put("b", null);
        store.putAll(UndoStack.CONSOLE, gone);

        ObjectStore.Undone undone = store.undo(me);
        assertEquals("c", undone.name());
        assertNull(store.get("c"));
        assertNull(store.undo(me));
    }

    @Test
    void unchangedEntriesAreNoStep(@TempDir Path root) throws IOException {
        ObjectStore store = new ObjectStore(root, 50);
        store.put(UndoStack.CONSOLE, "a", "type: HOLOGRAM\n");
        int before = store.undoSize(UndoStack.CONSOLE);
        Map<String, String> same = new LinkedHashMap<>();
        same.put("a", "type: HOLOGRAM\n");
        same.put("missing", null);
        assertEquals(ObjectStore.Result.OK, store.putAll(UndoStack.CONSOLE, same));
        assertEquals(before, store.undoSize(UndoStack.CONSOLE));
        assertEquals(List.of("a"), store.all().stream().map(object -> object.name()).toList());
    }

    @Test
    void lookHintTextFollowsWhatAClickDoes() throws Exception {
        DisplayObject board = DisplayObject.parse("board", String.join(NL, "type: HOLOGRAM", "pages: [[a], [b]]", ""));
        DisplayObject talker = DisplayObject.parse("npc", String.join(NL, "type: NPC", "reactions:",
                "- {trigger: CLICK, effect: MESSAGE, value: hi}", ""));
        DisplayObject shop = DisplayObject.parse("shop", String.join(NL, "type: NPC", "reactions:",
                "- {trigger: CLICK, effect: COMMAND, value: shop}", "- {trigger: CLICK, effect: MESSAGE, value: hi}", ""));
        assertEquals("page", LookHint.kind(List.of(board)));
        assertEquals("talk", LookHint.kind(List.of(talker)));
        assertEquals(LookHint.STANDARD_KIND, LookHint.kind(List.of(shop)));
    }

    @Test
    void packsLandInFrontOfThePlayer() {
        Position placed = PackFile.ahead(new Position("world", 0.0D, 64.0D, 0.0D, 0.0F, 0.0F), 3.0D);
        assertEquals(3.0D, placed.z(), 1.0E-9D);
        assertEquals(0.0D, placed.x(), 1.0E-9D);
        Position west = PackFile.ahead(new Position("world", 0.0D, 64.0D, 0.0D, 90.0F, 0.0F), 3.0D);
        assertEquals(-3.0D, west.x(), 1.0E-9D);
    }
}
