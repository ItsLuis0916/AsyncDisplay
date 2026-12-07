package dev.luis.asyncDisplay.util;

import dev.luis.asyncDisplay.dialog.Labels;
import dev.luis.asyncDisplay.editor.ValueCheck;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SimilarTest {

    private static final List<String> ITEMS = List.of("diamond_sword", "diamond_shovel", "diamond", "stone_sword",
            "golden_sword", "stick");

    @Test
    void typedItemNamesAreNormalised() {
        assertEquals("minecraft:diamond_sword", Labels.fullId("diamond sword"));
        assertEquals("minecraft:diamond_sword", Labels.fullId(" DIAMOND_SWORD "));
        assertEquals("minecraft:diamond_sword", Labels.fullId("Minecraft:Diamond_Sword"));
        assertEquals("minecraft:stick[item_name='A b']", Labels.fullId("Stick[item_name='A b']"));
    }

    @Test
    void aWrongNameGetsTheThreeClosest() {
        assertEquals(List.of("diamond_sword", "diamond_shovel", "diamond"),
                Similar.closest("diamond_swrod", ITEMS, 3));
    }

    @Test
    void theCheckNamesTheClosestItems() {
        YamlConfiguration schema = YamlConfiguration.loadConfiguration(new InputStreamReader(
                SimilarTest.class.getResourceAsStream("/schema.yml"), StandardCharsets.UTF_8));
        ValueCheck check = new ValueCheck(schema, null, ITEMS::contains, raw -> true, raw -> true)
                .similarItems(raw -> Similar.closest(Labels.shortId(raw), ITEMS, 3));
        YamlConfiguration after = new YamlConfiguration();
        after.set("item", "minecraft:diamant_sword");
        ValueCheck.Problem problem = check.check(new YamlConfiguration(), after);
        assertEquals("invalid.item-near", problem.message());
        assertEquals("diamond_sword, diamond_shovel, golden_sword", problem.allowed());
    }
}
