package dev.luis.asyncDisplay.dialog;

import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AttachChoiceTest {

    private static DisplayObject object(String name, ObjectType type, String world, double x, String attach) {
        String yaml = "type: " + type.name() + "\n" + (attach == null ? "" : "attach:\n  to: " + attach + "\n");
        return new DisplayObject(name, name, type, new Position(world, x, 64.0D, 0.0D, 0.0F, 0.0F), yaml);
    }

    @Test
    void targetsAreNpcsAndModelsInThisWorldNearestFirst() {
        List<DisplayObject> all = List.of(
                object("far", ObjectType.NPC, "world", 30.0D, null),
                object("near", ObjectType.MODEL, "world", 2.0D, null),
                object("label", ObjectType.HOLOGRAM, "world", 1.0D, "near"),
                object("free", ObjectType.HOLOGRAM, "world", 5.0D, null),
                object("nether", ObjectType.NPC, "world_nether", 1.0D, null),
                object("self", ObjectType.NPC, "world", 0.0D, null));
        Position from = new Position("world", 0.0D, 64.0D, 0.0D, 0.0F, 0.0F);
        assertEquals(List.of("near", "far"),
                AttachChoice.targets(all, "self", from, 12).stream().map(DisplayObject::name).toList());
        assertEquals(List.of("near"), AttachChoice.targets(all, "self", from, 1).stream().map(DisplayObject::name).toList());
        assertEquals(List.of("free"), AttachChoice.free(all, from, 12).stream().map(DisplayObject::name).toList());
        assertEquals(List.of("label"), AttachChoice.followers(all, "near"));
        assertNull(AttachChoice.follows(all.get(3)));
        assertEquals("near", AttachChoice.follows(all.get(2)));
    }

    @Test
    void newLabelsAreNamedAfterTheirNpc() {
        assertEquals("hologram_guide", AttachChoice.hologramName("npc_guide", name -> false));
        assertEquals("shopkeeper_hologram", AttachChoice.hologramName("shopkeeper", name -> false));
        Set<String> taken = Set.of("hologram_guide", "hologram_guide-2");
        assertEquals("hologram_guide-3", AttachChoice.hologramName("npc_guide", taken::contains));
    }
}
