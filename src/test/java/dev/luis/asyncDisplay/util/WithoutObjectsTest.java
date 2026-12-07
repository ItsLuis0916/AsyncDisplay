package dev.luis.asyncDisplay.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class WithoutObjectsTest {

    @Test
    void spritesAndHeadsAreRemovedForBedrockForms() {
        Component label = TextFormat.withoutObjects(
                TextFormat.parse("<sprite:items:item/oak_sign> <white>Holograms <head:Notch>"));
        assertFalse(hasObject(label));
        assertEquals(" Holograms ", PlainTextComponentSerializer.plainText().serialize(label));
    }

    @Test
    void plainTextAndMissingTooltipsStay() {
        assertEquals("Save", PlainTextComponentSerializer.plainText()
                .serialize(TextFormat.withoutObjects(TextFormat.parse("<green>Save"))));
        assertNull(TextFormat.withoutObjects(null));
    }

    private static boolean hasObject(Component component) {
        return component instanceof ObjectComponent || component.children().stream().anyMatch(WithoutObjectsTest::hasObject);
    }
}
