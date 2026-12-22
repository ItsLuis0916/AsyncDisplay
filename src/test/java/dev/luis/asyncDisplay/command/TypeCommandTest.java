package dev.luis.asyncDisplay.command;

import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TypeCommandTest {

    private static DisplayObject object(String name, String type) throws Exception {
        return DisplayObject.parse(name, "type: " + type + "\nposition: {world: w, x: 0, y: 0, z: 0}\n");
    }

    @Test
    void theShortcutFollowsTheConfigAndLeavesForeignCommandsAlone() {
        Map<String, Command> known = new HashMap<>();
        CommandMap map = (CommandMap) Proxy.newProxyInstance(CommandMap.class.getClassLoader(),
                new Class<?>[]{CommandMap.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getKnownCommands")) return known;
                    Command command = (Command) args[1];
                    known.put(args[0] + ":" + command.getName(), command);
                    return known.putIfAbsent(command.getName(), command) == null;
                });
        Supplier<Command> make = () -> new TypeCommand(null, "npc", ObjectType.NPC, "d");

        assertFalse(TypeCommand.sync(map, "asyncdisplay", "npc", false, make));
        assertTrue(TypeCommand.sync(map, "asyncdisplay", "npc", true, make));
        assertFalse(TypeCommand.sync(map, "asyncdisplay", "npc", true, make));
        assertEquals(Set.of("npc", "asyncdisplay:npc"), known.keySet());
        assertTrue(TypeCommand.sync(map, "asyncdisplay", "npc", false, make));
        assertTrue(known.isEmpty());

        Command foreign = new Command("npc") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                return true;
            }
        };
        known.put("npc", foreign);
        assertTrue(TypeCommand.sync(map, "asyncdisplay", "npc", true, make));
        assertTrue(TypeCommand.sync(map, "asyncdisplay", "npc", false, make));
        assertEquals(Map.of("npc", foreign), known);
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
