package dev.luis.asyncDisplay.dialog;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class Replies {

    private final List<Component> heard = new CopyOnWriteArrayList<>();
    private final CommandSender sender;

    public Replies(CommandSender target) {
        Class<?> face = target instanceof Player ? Player.class : CommandSender.class;
        sender = (CommandSender) Proxy.newProxyInstance(face.getClassLoader(),
                new Class<?>[]{face}, (proxy, method, args) -> {
                    if (method.getName().equals("sendMessage") && args != null) {
                        for (Object argument : args) {
                            if (argument instanceof Component component) {
                                heard.add(component);
                                return null;
                            }
                        }
                    }
                    try {
                        return method.invoke(target, args);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                });
    }

    public CommandSender sender() {
        return sender;
    }

    public String last(String prefix) {
        if (heard.isEmpty()) return "";
        String text = PlainTextComponentSerializer.plainText().serialize(heard.get(heard.size() - 1));
        return text.startsWith(prefix) ? text.substring(prefix.length()) : text;
    }
}
