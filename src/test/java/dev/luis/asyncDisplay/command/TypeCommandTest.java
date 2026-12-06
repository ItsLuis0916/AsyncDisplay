package dev.luis.asyncDisplay.command;

import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TypeCommandTest {

    private static DisplayObject object(String name, String type) throws Exception {
        return DisplayObject.parse(name, "type: " + type + "\nposition: {world: w, x: 0, y: 0, z: 0}\n");
    }

    @Test
    void completesOnlyNamesOfTheRightType() throws Exception {
        List<DisplayObject> all = List.of(object("npc_store", "NPC"), object("npc_rtp", "NPC"),
                object("hologram_store", "HOLOGRAM"), object("nice_sign", "HOLOGRAM"));
        assertEquals(List.of("npc_rtp", "npc_store"), TypeCommand.names(all, ObjectType.NPC, ""));
        assertEquals(List.of("npc_rtp"), TypeCommand.names(all, ObjectType.NPC, "NPC_R"));
        assertEquals(List.of("nice_sign"), TypeCommand.names(all, ObjectType.HOLOGRAM, "n"));
        assertEquals(List.of(), TypeCommand.names(all, ObjectType.MODEL, ""));
    }
}
