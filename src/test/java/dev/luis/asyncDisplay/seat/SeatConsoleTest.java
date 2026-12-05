package dev.luis.asyncDisplay.seat;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.store.ObjectStore;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeatConsoleTest {

    @TempDir
    Path root;

    private static <T> T fake(Class<T> type, BiFunction<String, Object[], Object> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> {
                        Object answer = answers.apply(method.getName(), args);
                        yield answer == null && method.getReturnType() == boolean.class ? Boolean.FALSE : answer;
                    }
                }));
    }

    @Test
    void consoleGetsTheAnswerBeforeTheCommandReturns() throws Exception {
        List<String> received = new CopyOnWriteArrayList<>();
        CommandSender console = fake(CommandSender.class, (name, args) -> {
            if (name.equals("sendMessage") && args[0] instanceof Component text) {
                received.add(PlainTextComponentSerializer.plainText().serialize(text));
            }
            return null;
        });
        ScheduledTask scheduled = fake(ScheduledTask.class, (name, args) -> null);
        EntityScheduler scheduler = fake(EntityScheduler.class, (name, args) -> {
            if (!name.equals("run")) return null;
            @SuppressWarnings("unchecked")
            Consumer<ScheduledTask> body = (Consumer<ScheduledTask>) args[1];
            CompletableFuture.delayedExecutor(50L, TimeUnit.MILLISECONDS).execute(() -> body.accept(scheduled));
            return scheduled;
        });
        Player target = fake(Player.class, (name, args) -> switch (name) {
            case "getName" -> "Tester";
            case "getScheduler" -> scheduler;
            default -> null;
        });
        YamlConfiguration text = new YamlConfiguration();
        text.set("seat.not-free", "{player} cannot sit on {seat}");
        Constructor<Messages> constructor = Messages.class.getDeclaredConstructor(YamlConfiguration.class);
        constructor.setAccessible(true);
        Messages messages = constructor.newInstance(text);
        List<Boolean> owned = new ArrayList<>(List.of(false));
        SeatManager seats = new SeatManager(fake(Plugin.class, (name, args) -> null), new ObjectStore(root, 5),
                YamlConfiguration::new, () -> messages, id -> false, root, entity -> owned.getFirst());
        try {
            seats.force(console, target, "gone#0");
            assertEquals(List.of("Tester cannot sit on gone#0"), received);
            owned.set(0, true);
            seats.force(console, target, "gone#0");
            assertEquals(2, received.size());
        } finally {
            seats.shutdown();
        }
    }
}
