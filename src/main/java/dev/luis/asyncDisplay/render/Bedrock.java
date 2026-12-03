package dev.luis.asyncDisplay.render;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

public final class Bedrock {

    private final Object api;
    private final Method check;

    private Bedrock(Object api, Method check) {
        this.api = api;
        this.check = check;
    }

    public static Bedrock detect(boolean enabled) {
        Plugin floodgate = Bukkit.getPluginManager().getPlugin("floodgate");
        if (!enabled || floodgate == null || !floodgate.isEnabled()) return new Bedrock(null, null);
        try {
            Class<?> type = Class.forName("org.geysermc.floodgate.api.FloodgateApi", true,
                    floodgate.getClass().getClassLoader());
            Object api = type.getMethod("getInstance").invoke(null);
            return new Bedrock(api, type.getMethod("isFloodgatePlayer", UUID.class));
        } catch (ReflectiveOperationException exception) {
            return new Bedrock(null, null);
        }
    }

    public boolean is(UUID uuid) {
        if (api == null) return false;
        try {
            return (boolean) check.invoke(api, uuid);
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }
}
