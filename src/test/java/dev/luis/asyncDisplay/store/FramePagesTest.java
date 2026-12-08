package dev.luis.asyncDisplay.store;

import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.life.Pages;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FramePagesTest {

    private static final List<String> BOARDS = List.of("fa_te_typewriter_board", "fa_tr_sounds_flip", "fg_an_bar_bar",
            "fg_an_frames_tips", "fg_an_transitions_slide", "fg_ed_commands_pager");

    @TempDir
    Path root;

    private static String old(String name) throws Exception {
        try (InputStream in = FramePagesTest.class.getResourceAsStream("/old/" + name + ".yml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static YamlConfiguration load(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return config;
    }

    private static AnimationSettings played(String name, String yaml) throws Exception {
        return HologramSpec.read(name, load(yaml), 48.0F).animation();
    }

    @Test
    void oldBoardsPlayTheSameFramesAsPages() throws Exception {
        for (String name : BOARDS) {
            String before = old(name);
            String after = OldKeys.migrate(before);
            YamlConfiguration migrated = load(after);
            assertFalse(migrated.contains("animation.frames"), name);
            assertTrue(migrated.isList(Pages.KEY), name);
            assertFalse(migrated.getBoolean(Pages.CLICK, true), name);
            assertFalse(Pages.read(migrated).click(), name);

            AnimationSettings was = played(name, before);
            AnimationSettings now = played(name, after);
            assertEquals(was.frames().size(), now.frames().size(), name);
            for (int i = 0; i < was.frames().size(); i++) {
                Frame a = was.frames().get(i);
                Frame b = now.frames().get(i);
                assertEquals(a.lines(), b.lines(), name + " " + i);
                assertEquals(a.durationMillis(), b.durationMillis(), name + " " + i);
                assertEquals(a.clickCommand(), b.clickCommand(), name + " " + i);
            }
            assertEquals(was.transition(), now.transition(), name);
            assertEquals(was.isLoop(), now.isLoop(), name);
            assertSame(after, OldKeys.migrate(after), name);
        }
    }

    @Test
    void ownDurationsStayOnTheirPage() throws Exception {
        YamlConfiguration tips = load(OldKeys.migrate(old("fg_an_frames_tips")));
        assertEquals(3L, tips.getLong(Pages.EVERY));
        assertEquals(5L, ((java.util.Map<?, ?>) tips.getList(Pages.KEY).get(1)).get(Pages.SECONDS) instanceof Number n
                ? n.longValue() : -1L);
    }

    @Test
    void clickPagesStayWithTheirPlayer() throws Exception {
        YamlConfiguration config = load("type: HOLOGRAM\ncontent: TEXT\ntext: [a]\npages:\n- [a]\n- [b]\npage-every-seconds: 5\n");
        assertTrue(Pages.read(config).click());
        assertNull(HologramSpec.read("x", config, 48.0F).animation());
    }

    @Test
    void scanMigratesOnceAndKeepsABackup() throws Exception {
        Path objects = Files.createDirectories(root.resolve("objects"));
        Files.writeString(objects.resolve("tips.yml"), old("fg_an_frames_tips"));
        ObjectStore store = new ObjectStore(root, 50);
        store.scan();
        assertNotNull(store.get("tips"));
        assertTrue(store.get("tips").config().isList(Pages.KEY));
        try (Stream<Path> backups = Files.walk(root.resolve("backups"))) {
            assertTrue(backups.anyMatch(path -> path.getFileName().toString().equals("tips.yml")));
        }
        String written = Files.readString(objects.resolve("tips.yml"));
        assertTrue(store.scan().isEmpty());
        assertEquals(written, Files.readString(objects.resolve("tips.yml")));
    }
}
