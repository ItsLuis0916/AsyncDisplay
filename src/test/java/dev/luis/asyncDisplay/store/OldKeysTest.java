package dev.luis.asyncDisplay.store;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OldKeysTest {

    private static final String BANK = """
            type: NPC
            actions:
              right:
              - message:<white>Nice spawn, right?
              cooldown-millis: 1500
            reactions:
            - trigger: RIGHT_CLICK
              effect: PARTICLE
              value: note
            """;

    private static YamlConfiguration load(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return config;
    }

    @Test
    void clickActionsBecomeClickReactionsAfterTheOldOnes() throws Exception {
        YamlConfiguration config = load(OldKeys.migrate(BANK));
        assertFalse(config.contains("actions"));
        List<Map<?, ?>> reactions = config.getMapList("reactions");
        assertEquals(2, reactions.size());
        assertEquals("PARTICLE", reactions.get(0).get("effect"));
        Map<?, ?> moved = reactions.get(1);
        assertEquals("RIGHT_CLICK", moved.get("trigger"));
        assertEquals("MESSAGE", moved.get("effect"));
        assertEquals("<white>Nice spawn, right?", moved.get("value"));
        assertEquals(1500, ((Number) moved.get("cooldown-millis")).intValue());
    }

    @Test
    void sameOnBothButtonsBecomesOneClick() throws Exception {
        YamlConfiguration config = load(OldKeys.migrate("""
                type: NPC
                actions:
                  left: [ shop, "console: give %player% diamond" ]
                  right: [ shop, "console: give %player% diamond" ]
                """));
        List<Map<?, ?>> reactions = config.getMapList("reactions");
        assertEquals(2, reactions.size());
        assertEquals("CLICK", reactions.get(0).get("trigger"));
        assertEquals("COMMAND", reactions.get(0).get("effect"));
        assertEquals("shop", reactions.get(0).get("value"));
        assertEquals("CONSOLE", reactions.get(1).get("effect"));
        assertEquals("give %player% diamond", reactions.get(1).get("value"));
        assertFalse(reactions.get(0).containsKey("cooldown-millis"));
    }

    @Test
    void eachButtonKeepsItsOwnTriggerAndPageStepsAreDropped() throws Exception {
        YamlConfiguration config = load(OldKeys.migrate("""
                type: NPC
                actions:
                  left: "server: lobby"
                  right: [ "sound: block.note_block.bell 1 1.2", "page_next" ]
                """));
        List<Map<?, ?>> reactions = config.getMapList("reactions");
        assertEquals(2, reactions.size());
        assertEquals("RIGHT_CLICK", reactions.get(0).get("trigger"));
        assertEquals("SOUND", reactions.get(0).get("effect"));
        assertEquals("block.note_block.bell 1 1.2", reactions.get(0).get("value"));
        assertEquals("LEFT_CLICK", reactions.get(1).get("trigger"));
        assertEquals("SERVER", reactions.get(1).get("effect"));
    }

    @Test
    void hintBecomesAnActionbarReaction() throws Exception {
        Map<?, ?> own = load(OldKeys.migrate("type: NPC\nhint:\n  text: ' Right click: shop '\n"))
                .getMapList("reactions").getFirst();
        assertEquals("LOOK", own.get("trigger"));
        assertEquals("ACTIONBAR", own.get("effect"));
        assertEquals("Right click: shop", own.get("value"));
        YamlConfiguration off = load(OldKeys.migrate("type: NPC\nhint:\n  enabled: false\n  text: x\n"));
        assertEquals("", off.getMapList("reactions").getFirst().get("value"));
        YamlConfiguration standard = load(OldKeys.migrate("type: NPC\nhint:\n  enabled: true\n"));
        assertFalse(standard.contains("hint"));
        assertFalse(standard.contains("reactions"));
    }

    @Test
    void untouchedAndBrokenFilesStayAsTheyAre() {
        String plain = "type: NPC\nreactions:\n- trigger: LOOK\n  effect: GLOW\n";
        assertSame(plain, OldKeys.migrate(plain));
        String broken = "type: NPC\nactions: [ unclosed\n";
        assertSame(broken, OldKeys.migrate(broken));
        String odd = "type: NPC\nreactions: nope\nhint:\n  text: x\n";
        assertSame(odd, OldKeys.migrate(odd));
    }

    @Test
    void loadingRewritesTheFileOnceAndKeepsABackup(@TempDir Path root) throws Exception {
        Path objects = root.resolve("objects");
        Files.createDirectories(objects);
        Files.writeString(objects.resolve("bank.yml"), BANK);
        ObjectStore store = new ObjectStore(root, 10);
        store.scan();
        String written = Files.readString(objects.resolve("bank.yml"));
        assertFalse(load(written).contains("actions"));
        assertEquals(2, store.get("bank").config().getMapList("reactions").size());
        try (Stream<Path> backups = Files.list(root.resolve("backups"))) {
            Path backup = backups.findFirst().orElseThrow().resolve("bank.yml");
            assertEquals(BANK, Files.readString(backup));
        }
        assertTrue(store.scan().isEmpty());
        assertEquals(written, Files.readString(objects.resolve("bank.yml")));
    }
    @Test
    void modelClickAndNearTriggersBecomeAnimationReactions() throws Exception {
        YamlConfiguration click = load(OldKeys.migrate("""
                type: MODEL
                animation:
                  trigger: CLICK
                  click-button: RIGHT
                  clip: open
                  repeat: true
                """));
        assertEquals("NONE", click.getString("animation.trigger"));
        assertFalse(click.contains("animation.click-button"));
        assertFalse(click.contains("animation.repeat"));
        assertEquals(List.of(Map.of("trigger", "RIGHT_CLICK", "effect", "ANIMATION", "value", "open")),
                click.getMapList("reactions"));

        YamlConfiguration near = load(OldKeys.migrate("""
                type: MODEL
                animation:
                  trigger: near
                  near-radius: 4.5
                reactions:
                - trigger: LOOK
                  effect: GLOW
                """));
        assertEquals(2, near.getMapList("reactions").size());
        assertEquals(Map.of("trigger", "NEAR", "range", 4.5D, "effect", "ANIMATION", "value", ""),
                near.getMapList("reactions").get(1));
        assertFalse(near.contains("animation.near-radius"));

        String loop = "type: MODEL\nanimation:\n  trigger: LOOP\n";
        assertSame(loop, OldKeys.migrate(loop));
        String hologram = "type: HOLOGRAM\nreactions:\n- trigger: NEAR\n  effect: POP\n";
        assertSame(hologram, OldKeys.migrate(hologram));
    }
}
