package dev.luis.asyncDisplay.command;

import dev.luis.asyncDisplay.Main;
import dev.luis.asyncDisplay.config.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import sun.reflect.ReflectionFactory;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConsoleTourTest {

    @Test
    void consoleCannotOpenTheTourPage() throws Exception {
        YamlConfiguration text = new YamlConfiguration();
        text.set("players-only", "players only");
        Constructor<Messages> constructor = Messages.class.getDeclaredConstructor(YamlConfiguration.class);
        constructor.setAccessible(true);
        Main plugin = (Main) ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(Main.class, Object.class.getDeclaredConstructor()).newInstance();
        Field messages = Main.class.getDeclaredField("messages");
        messages.setAccessible(true);
        messages.set(plugin, constructor.newInstance(text));
        List<String> received = new ArrayList<>();
        CommandSender console = (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, args) -> {
                    if (method.getName().equals("sendMessage") && args[0] instanceof Component component) {
                        received.add(PlainTextComponentSerializer.plainText().serialize(component));
                    }
                    return null;
                });
        Method dispatch = DisplayCommand.class.getDeclaredMethod("dispatch", CommandSender.class, String[].class);
        dispatch.setAccessible(true);
        dispatch.invoke(new DisplayCommand(plugin), console, new String[]{"tour"});
        assertEquals(List.of("players only"), received);
    }
}
