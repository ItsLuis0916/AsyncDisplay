package dev.luis.asyncDisplay.store;

import dev.luis.asyncDisplay.menu.MenuSpec;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

class PagedMenuTest {

    private static String old(String name) throws Exception {
        try (InputStream in = PagedMenuTest.class.getResourceAsStream("/old/" + name + ".yml")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static YamlConfiguration load(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return config;
    }

    @Test
    void clickablePagesBecomeAMenuWithTheSameButtons() throws Exception {
        YamlConfiguration before = load(old("fg_an_pages_menu"));
        String after = OldKeys.migrate(old("fg_an_pages_menu"));
        YamlConfiguration menu = load(after);
        assertEquals(ObjectType.MENU, DisplayObject.parse("menu", after).type());
        assertFalse(menu.contains("animation.interactive"));
        assertEquals(before.getDouble("position.x"), menu.getDouble("position.x"));
        assertEquals(before.getString("style.billboard"), menu.getString("style.billboard"));

        MenuSpec spec = MenuSpec.read(menu, null);
        assertEquals(MenuSpec.Layout.LIST, spec.layout());
        assertEquals("home", spec.start());
        assertEquals(List.of("home", "rules", "rewards"), List.copyOf(spec.pages().keySet()));
        assertFalse(spec.autoBack());

        List<MenuSpec.MenuButton> home = spec.page("home").buttons();
        assertEquals(7, home.size());
        assertEquals("<#FFE23B><b>SERVER MENU</b>", home.get(0).label());
        assertEquals(MenuSpec.Action.NONE, home.get(0).action());
        assertEquals(MenuSpec.Action.PAGE, home.get(3).action());
        assertEquals("rules", home.get(3).value());
        assertEquals(MenuSpec.Action.MESSAGE, home.get(5).action());
        assertEquals(MenuSpec.Action.CONSOLE, home.get(6).action());
        assertEquals("minecraft:give %player% minecraft:cookie 1", home.get(6).value());

        List<MenuSpec.MenuButton> rewards = spec.page("rewards").buttons();
        assertEquals("rules", rewards.get(5).value());
        assertEquals("home", rewards.get(6).value());
        assertSame(after, OldKeys.migrate(after));
    }

    @Test
    void hoverTextAndScaleMoveWithIt() throws Exception {
        YamlConfiguration menu = load(OldKeys.migrate(old("fg_an_hover_kits")));
        MenuSpec spec = MenuSpec.read(menu, null);
        MenuSpec.MenuButton starter = spec.page("kits").buttons().get(3);
        assertEquals("<#8BF808>Starter <dark_gray>· <#8BF808>free", starter.hoverLabel());
        assertEquals(MenuSpec.Action.MESSAGE, starter.action());
        assertEquals(1.3D, spec.hoverScale(), 1.0E-9D);
        assertFalse(menu.contains("animation"));
    }

    @Test
    void switchedOffPagesAndFramesThatCannotPlayAreDropped() throws Exception {
        String off = "type: HOLOGRAM\ncontent: TEXT\ntext: [x]\nanimation:\n  interactive:\n    enabled: false\n"
                + "    pages:\n      a:\n        lines: [x]\n";
        YamlConfiguration hologram = load(OldKeys.migrate(off));
        assertEquals("HOLOGRAM", hologram.getString("type"));
        assertFalse(hologram.contains("animation"));
        assertEquals(List.of("x"), hologram.getStringList("text"));
        YamlConfiguration npc = load(OldKeys.migrate("type: NPC\nanimation:\n  frames:\n  - [a]\n"));
        assertFalse(npc.contains("animation.frames"));
        assertFalse(npc.contains("pages"));
    }
}
