package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpawnNpcTest {

    private static YamlConfiguration template() throws Exception {
        try (Reader reader = new InputStreamReader(
                SpawnNpcTest.class.getResourceAsStream("/templates/npc/spawn-npc.yml"), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static Map<String, String> values() {
        Map<String, String> values = new HashMap<>();
        values.put("name", "shop");
        values.put("title", "SHOP");
        values.put("color", "#FCD80E");
        values.put("symbol", "⚐");
        values.put("line1", "Buy and sell");
        values.put("line2", "everything");
        values.put("command", "shop");
        values.put("skin", "Lemon");
        values.put("emote", "wave");
        return values;
    }

    @Test
    void commandNpcGetsLookNearAndClickReactionsAndAHologramAboveIt() throws Exception {
        SpawnNpc.Plan plan = SpawnNpc.build(template(), values(), List.of(), true,
                new Position("world", 1.5D, -59.0D, 2.5D, 90.0F, 0.0F));
        assertEquals("npc_shop", plan.npc());
        assertEquals("hologram_shop", plan.hologram());
        YamlConfiguration npc = new YamlConfiguration();
        npc.loadFromString(plan.npcYaml());
        List<Map<?, ?>> reactions = npc.getMapList("reactions");
        assertEquals(6, reactions.size());
        assertEquals("#FCD80E", reactions.get(0).get("color"));
        assertEquals("wave", reactions.get(3).get("value"));
        assertEquals("COMMAND", reactions.get(4).get("effect"));
        assertEquals("shop", reactions.get(4).get("value"));
        assertEquals("Lemon", npc.getString("skin"));
        assertEquals(30.0D, npc.getDouble("look.radius"));
        assertEquals(-59.0D, npc.getDouble("position.y"));

        YamlConfiguration hologram = new YamlConfiguration();
        hologram.loadFromString(plan.hologramYaml());
        assertEquals("npc_shop", hologram.getString("attach.to"));
        assertEquals(-59.0D + 2.05D, hologram.getDouble("position.y"), 1.0E-9D);
        List<String> text = hologram.getStringList("text");
        assertEquals("<#FCD80E>⚐ <b>SHOP</b> ⚐", text.get(0));
        assertTrue(text.stream().noneMatch(line -> line.contains("Server NPC")));
        assertTrue(text.get(5).contains("/shop"));
    }

    @Test
    void titlePlaceholdersAreFilledToo() throws Exception {
        Map<String, String> values = values();
        values.put("title", "{NAME}");
        SpawnNpc.Plan plan = SpawnNpc.build(template(), values, List.of(), true,
                new Position("world", 0.0D, 0.0D, 0.0D, 0.0F, 0.0F));
        YamlConfiguration hologram = new YamlConfiguration();
        hologram.loadFromString(plan.hologramYaml());
        assertEquals("<#FCD80E>⚐ <b>SHOP</b> ⚐", hologram.getStringList("text").get(0));
    }

    @Test
    void messageNpcExpandsTheMessageLines() throws Exception {
        SpawnNpc.Plan plan = SpawnNpc.build(template(), values(), List.of("<white>first", "", "<white>second"), false,
                new Position("world", 0.0D, 0.0D, 0.0D, 0.0F, 0.0F));
        YamlConfiguration npc = new YamlConfiguration();
        npc.loadFromString(plan.npcYaml());
        Map<?, ?> click = npc.getMapList("reactions").get(4);
        assertEquals("MESSAGE", click.get("effect"));
        assertEquals(List.of("<white>", "<#FCD80E>⚐ <b>SHOP</b> ⚐", "", "<white>first", "", "<white>second", ""),
                click.get("value"));
        assertEquals("SOUND", npc.getMapList("reactions").get(5).get("effect"));
    }
}
