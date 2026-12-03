package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Placement;
import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.IntToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PlacementTest {

    @Test
    void skinsByUrlCannotBeTypedIn() throws Exception {
        YamlConfiguration schema = new YamlConfiguration();
        schema.set("types.skin", List.of("skin"));
        ValueCheck check = new ValueCheck(schema, null, raw -> true, raw -> true, raw -> true);
        YamlConfiguration typed = new YamlConfiguration();
        typed.set("skin", "https://example.org/skin.png");
        assertEquals("invalid.skin", check.check(new YamlConfiguration(), typed).message());
        typed.set("skin", "Notch");
        assertNull(check.check(new YamlConfiguration(), typed));
    }

    private static final IntToDoubleFunction FLAT = block -> block < -60 ? block + 1.0D : Double.NaN;

    @Test
    void clonedAndMovedNpcsStandOnTheGroundNotAtEyeHeight() {
        for (double eye : List.of(-58.64D, -57.35D)) {
            Position wanted = new Position("world", 2.5D, eye, 3.5D, 90.0F, 0.0F);
            for (ObjectType type : List.of(ObjectType.NPC, ObjectType.MODEL)) {
                YamlConfiguration config = new YamlConfiguration();
                Placement.move(config, Placement.settled(type, wanted, 64, FLAT));
                assertEquals(-60.0D, config.getDouble("position.y"));
                assertEquals(2.5D, config.getDouble("position.x"));
            }
            assertEquals(wanted, Placement.settled(ObjectType.HOLOGRAM, wanted, 64, FLAT));
        }
    }
}
