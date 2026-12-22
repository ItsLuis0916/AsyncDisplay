package dev.luis.asyncDisplay.tour;

import org.bukkit.Input;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TourSeatTest {

    private static <T> T proxy(Class<T> type, String method, Object value) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (self, called, args) -> called.getName().equals(method) ? value : null));
    }

    private static Player sneaking(boolean sneak) {
        return proxy(Player.class, "getCurrentInput", proxy(Input.class, "isSneak", sneak));
    }

    @Test
    void onlySneakingIsKeptInTheTourSeat() {
        assertTrue(TourManager.keepsSeat(sneaking(true)));
        assertFalse(TourManager.keepsSeat(sneaking(false)));
    }
}
