package dev.luis.asyncDisplay.render;

import dev.luis.asyncDisplay.profile.ProfileSettings;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProfileCardWithoutPapiTest {

    private static final class WithoutPapi extends URLClassLoader {

        private WithoutPapi(URL classes) {
            super(new URL[]{classes}, ProfileCardWithoutPapiTest.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("me.clip.")) throw new ClassNotFoundException(name);
            if (!name.startsWith("dev.luis.")) return super.loadClass(name, resolve);
            Class<?> loaded = findLoadedClass(name);
            return loaded != null ? loaded : findClass(name);
        }
    }

    @Test
    void cardRowsShowTheEmptyText() throws Exception {
        server();
        YamlConfiguration file = new YamlConfiguration();
        file.set("profile.lines", List.of("{name}", "Balance %vault_eco_balance%"));
        file.set("profile.empty", "-");
        try (WithoutPapi loader = new WithoutPapi(ProfileSettings.class.getProtectionDomain()
                .getCodeSource().getLocation())) {
            Class<?> settings = loader.loadClass(ProfileSettings.class.getName());
            Object read = settings.getMethod("read", org.bukkit.configuration.ConfigurationSection.class)
                    .invoke(null, file);
            Method resolve = loader.loadClass("dev.luis.asyncDisplay.render.ProfileBoards")
                    .getDeclaredMethod("resolve", String.class, settings);
            resolve.setAccessible(true);
            assertEquals(List.of("Alex", "Balance -"), resolve.invoke(null, "Alex", read));
        } finally {
            Field server = Bukkit.class.getDeclaredField("server");
            server.setAccessible(true);
            server.set(null, null);
        }
    }

    private static void server() throws Exception {
        OfflinePlayer owner = stub(OfflinePlayer.class);
        Field server = Bukkit.class.getDeclaredField("server");
        server.setAccessible(true);
        server.set(null, Proxy.newProxyInstance(Server.class.getClassLoader(), new Class<?>[]{Server.class},
                (proxy, method, args) -> method.getName().equals("getOfflinePlayerIfCached") ? owner : null));
    }

    private static <T> T stub(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> null));
    }
}
