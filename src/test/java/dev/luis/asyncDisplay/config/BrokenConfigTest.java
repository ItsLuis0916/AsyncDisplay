package dev.luis.asyncDisplay.config;

import dev.luis.asyncDisplay.Main;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrokenConfigTest {

    private static final YamlMerge.Broken BROKEN = new YamlMerge.Broken(3, "mistake");

    @Test
    void aBrokenConfigOnReloadKeepsTheLoadedSettings() {
        assertEquals("yml.kept", Main.brokenKey("yml.", "config.yml", BROKEN, true));
        assertEquals("yml.kept-unreadable", Main.brokenKey("yml.", "config.yml", new YamlMerge.Broken(0, ""), true));
        assertEquals("yml.broken", Main.brokenKey("yml.", "config.yml", BROKEN, false));
        assertEquals("yml.broken", Main.brokenKey("yml.", "messages.yml", BROKEN, true));
    }
}
