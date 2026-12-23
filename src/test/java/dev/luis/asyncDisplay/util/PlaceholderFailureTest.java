package dev.luis.asyncDisplay.util;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PlaceholderFailureTest {

    @Test
    void aThrowingExpansionDoesNotReachTheRenderer() throws ReflectiveOperationException {
        Field available = Placeholders.class.getDeclaredField("available");
        available.setAccessible(true);
        available.set(null, true);
        try {
            assertNull(Placeholders.offline(null, "%broken_value%"));
        } finally {
            available.set(null, false);
        }
    }

    @Test
    void onlyRowsWithNothingButTheNameSkipTheMainThread() throws ReflectiveOperationException {
        Field available = Placeholders.class.getDeclaredField("available");
        available.setAccessible(true);
        available.set(null, true);
        Player luis = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, args) -> "Luis");
        try {
            assertEquals("<gray>Hello Luis, Luis!", Placeholders.named(luis, "<gray>Hello %player_name%, %player%!"));
            assertEquals("50% off", Placeholders.named(luis, "50% off"));
            assertNull(Placeholders.named(luis, "%player_name% %vault_rank%"));
            assertNull(Placeholders.named(luis, "[if: perm:x] %player_name%"));
        } finally {
            available.set(null, false);
        }
    }
}
