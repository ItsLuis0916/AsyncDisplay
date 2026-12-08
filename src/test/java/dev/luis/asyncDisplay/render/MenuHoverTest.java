package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.menu.MenuSpec;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuHoverTest {

    private static MenuSpec.MenuButton button(MenuSpec.Action action) {
        return new MenuSpec.MenuButton(MenuSpec.Kind.TEXT, "", "", "row", "", action, "rules", List.of(), "");
    }

    @Test
    void onlyClickableButtonsLightUp() {
        List<MenuSpec.MenuButton> buttons = List.of(button(MenuSpec.Action.NONE), button(MenuSpec.Action.PAGE));
        assertEquals(-1, MenuEngine.clickable(buttons, 0));
        assertEquals(1, MenuEngine.clickable(buttons, 1));
        assertEquals(-1, MenuEngine.clickable(buttons, -1));
        assertEquals(-1, MenuEngine.clickable(buttons, 2));
    }
}
