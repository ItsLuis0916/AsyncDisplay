package dev.luis.asyncDisplay.tour;

import dev.luis.asyncDisplay.config.Messages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TourCommandTest {

    @Test
    void adminFormsWithoutAPlayerShowTheUsage() throws Exception {
        YamlConfiguration text = new YamlConfiguration();
        text.set("tour.usage", "use {sub}");
        Constructor<Messages> constructor = Messages.class.getDeclaredConstructor(YamlConfiguration.class);
        constructor.setAccessible(true);
        Messages messages = constructor.newInstance(text);
        List<String> received = new ArrayList<>();
        CommandSender admin = (CommandSender) Proxy.newProxyInstance(CommandSender.class.getClassLoader(),
                new Class<?>[]{CommandSender.class}, (proxy, method, args) -> {
                    if (method.getName().equals("sendMessage") && args[0] instanceof Component component) {
                        received.add(PlainTextComponentSerializer.plainText().serialize(component));
                    }
                    return method.getReturnType() == boolean.class ? true : null;
                });
        TourCommand command = new TourCommand(null, null, () -> messages);
        command.execute(admin, "tour", new String[]{"start"});
        command.execute(admin, "tour", new String[]{"reset"});
        assertEquals(List.of("use start", "use reset"), received);
    }
}
