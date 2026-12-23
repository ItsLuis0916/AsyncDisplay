package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.life.Target;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.ObjDoubleConsumer;

public final class ApiHooks {

    public interface Click {
        boolean cancelled(Player player, String name, boolean left);
    }

    public interface Tick {
        void after(Map<UUID, Viewer> online, Function<String, Target> targets);

        default void looks(ObjDoubleConsumer<String> sink) {
        }
    }

    private static final Map<String, Set<UUID>> AUDIENCE = new ConcurrentHashMap<>();
    private static final Set<String> CLICKABLE = ConcurrentHashMap.newKeySet();
    private static volatile Click click = (player, name, left) -> false;
    private static volatile Tick tick = (online, targets) -> {
    };

    private ApiHooks() {
    }

    public static boolean sees(UUID viewer, String name) {
        if (AUDIENCE.isEmpty()) return true;
        Set<UUID> only = AUDIENCE.get(name);
        return only == null || only.contains(viewer);
    }

    public static void audience(String name, Collection<UUID> viewers) {
        if (viewers == null) AUDIENCE.remove(name);
        else AUDIENCE.put(name, Set.copyOf(viewers));
    }

    public static Set<UUID> audience(String name) {
        return AUDIENCE.get(name);
    }

    public static boolean clickable(String name) {
        return CLICKABLE.contains(name);
    }

    public static boolean carries(String carrier, boolean temporary) {
        return temporary || clickable(carrier);
    }

    public static void clickable(String name, boolean on) {
        if (on) CLICKABLE.add(name);
        else CLICKABLE.remove(name);
    }

    public static void forget(String name) {
        AUDIENCE.remove(name);
        CLICKABLE.remove(name);
    }

    public static void install(Click onClick, Tick onTick) {
        click = onClick;
        tick = onTick;
    }

    public static void reset() {
        click = (player, name, left) -> false;
        tick = (online, targets) -> {
        };
        AUDIENCE.clear();
        CLICKABLE.clear();
    }

    static boolean clicked(Player player, String name, boolean left) {
        return click.cancelled(player, name, left);
    }

    static void looks(ObjDoubleConsumer<String> sink) {
        tick.looks(sink);
    }

    static void ticked(Map<UUID, Viewer> online, Function<String, Target> targets) {
        tick.after(online, targets);
    }
}
