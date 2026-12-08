package dev.luis.asyncDisplay.hologram;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class EffectFrameTest {

    @Test
    void plainTextStaysStill() {
        assertNull(HologramSpec.effectFrame("a", null, List.of("<white>Hello")));
        AnimationSettings none = AnimationReader.read("a", new MemoryConfiguration());
        assertSame(none, HologramSpec.effectFrame("a", none, List.of("<white>Hello")));
        assertEquals(0, none.frames().size());
    }

    @Test
    void rowEffectOnPlainTextBecomesOneFrame() {
        List<String> text = List.of("<fx:typewriter:50><white>Hello", "<gray>World");
        AnimationSettings framed = HologramSpec.effectFrame("a", null, text);
        assertEquals(1, framed.frames().size());
        assertEquals(text, framed.frames().get(0).lines());
    }

    @Test
    void existingFramesAreKept() {
        AnimationSettings animation = AnimationReader.read("a", new MemoryConfiguration());
        animation.frames().add(new dev.luis.asyncDisplay.animation.Frame(List.of("<fx:rainbow>One"), 1000L));
        animation.frames().add(new dev.luis.asyncDisplay.animation.Frame(List.of("Two"), 1000L));
        assertSame(animation, HologramSpec.effectFrame("a", animation, List.of("<fx:rainbow>Text")));
        assertEquals(2, animation.frames().size());
    }
}
