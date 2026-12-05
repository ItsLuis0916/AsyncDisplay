package dev.luis.asyncDisplay.animation;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RendererForgetTest {

    @Test
    void forgettingABoardClearsEveryPerBoardMap() throws Exception {
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        Set<String> perBoard = Set.of("rowKeys", "lastSerial", "lastRefresh", "shownFrame", "shownSince", "lively", "layouts",
                "effectSounded");
        Set<String> perRow = Set.of("lastText", "armed", "barSerial", "effected", "sounded");
        List<Field> maps = new ArrayList<>();
        for (Field field : BoardRenderer.class.getDeclaredFields()) {
            if (!Map.class.isAssignableFrom(field.getType()) || Modifier.isStatic(field.getModifiers())) continue;
            assertTrue(perBoard.contains(field.getName()) || perRow.contains(field.getName()), field.getName());
            field.setAccessible(true);
            maps.add(field);
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) field.get(renderer);
            if (perBoard.contains(field.getName())) map.put("gone", null);
            else map.put("gone#0", null);
        }
        renderer.forget("gone");
        for (Field field : maps) assertTrue(((Map<?, ?>) field.get(renderer)).isEmpty(), field.getName());
    }
}
