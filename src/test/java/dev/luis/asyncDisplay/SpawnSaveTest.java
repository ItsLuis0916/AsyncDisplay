package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.editor.ObjectService;
import dev.luis.asyncDisplay.editor.SpawnNpc;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class SpawnSaveTest {

    private static YamlConfiguration load(String resource) throws Exception {
        try (Reader reader = new InputStreamReader(SpawnSaveTest.class.getResourceAsStream("/" + resource),
                StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    private static ValueCheck check() throws Exception {
        return new ValueCheck(load("schema.yml"), load("config.yml").getConfigurationSection("limits"),
                raw -> true, raw -> true, raw -> true, raw -> true, raw -> false, false);
    }

    private static SpawnNpc.Plan plan(boolean command) throws Exception {
        YamlConfiguration template = load("templates/npc/spawn-npc.yml");
        Map<String, String> values = new HashMap<>();
        values.put("name", "shop");
        values.put("title", "SHOP");
        values.put("color", "#00BFFC");
        values.put("symbol", "⚐");
        values.put("line1", "Buy and sell");
        values.put("line2", "everything");
        values.put("command", "shop");
        values.put("skin", "viewer");
        values.put("emote", "wave");
        return SpawnNpc.build(template, values, List.of("<white>Hello"), command,
                new Position("world", 0.5D, 64.0D, 0.5D, 90.0F, 0.0F));
    }

    @Test
    void theWizardPlanPassesTheCheckForBothClickKinds() throws Exception {
        ValueCheck check = check();
        for (boolean command : new boolean[]{true, false}) {
            SpawnNpc.Plan plan = plan(command);
            for (String yaml : List.of(plan.npcYaml(), plan.hologramYaml())) {
                YamlConfiguration config = new YamlConfiguration();
                config.loadFromString(yaml);
                assertNull(ObjectService.fresh(check, config, Set.of(plan.npc(), plan.hologram())), yaml);
            }
        }
    }

    @Test
    void realSettingsAreStillChecked() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(plan(true).npcYaml());
        config.set("nonsense", 1);
        assertNotNull(ObjectService.fresh(check(), config, Set.of()));
        YamlConfiguration label = new YamlConfiguration();
        label.loadFromString(plan(true).hologramYaml());
        assertNotNull(ObjectService.fresh(check(), label, Set.of()));
    }
}
