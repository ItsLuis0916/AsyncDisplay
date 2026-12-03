package dev.luis.asyncDisplay.editor;

import dev.luis.asyncDisplay.config.Messages;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.dialog.Dialogs;
import dev.luis.asyncDisplay.model.BdeClient;
import dev.luis.asyncDisplay.model.ModelData;
import dev.luis.asyncDisplay.model.ModelLibrary;
import dev.luis.asyncDisplay.model.ModelSpec;
import dev.luis.asyncDisplay.object.DisplayObject;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.Locale;
import java.util.function.Supplier;

public final class ModelImport {

    private static final String ID_PREFIX = "model-";

    private final JavaPlugin plugin;
    private final Supplier<Settings> settings;
    private final Supplier<Messages> messages;
    private final ObjectService service;
    private final Dialogs dialogs;
    private final ModelLibrary library;
    private final BdeClient client;

    public ModelImport(JavaPlugin plugin, Supplier<Settings> settings, Supplier<Messages> messages,
                       ObjectService service, Dialogs dialogs, ModelLibrary library, BdeClient client) {
        this.plugin = plugin;
        this.settings = settings;
        this.messages = messages;
        this.service = service;
        this.dialogs = dialogs;
        this.library = library;
        this.client = client;
    }

    public void run(Player player, String source, String requested) {
        boolean remote = BdeClient.isId(source);
        if (!remote && !ModelSpec.validFile(source)) {
            messages.get().send(player, "model.bad-source");
            return;
        }
        String name = requested != null ? requested
                : remote ? ID_PREFIX + source : source.toLowerCase(Locale.ROOT);
        if (!free(player, name)) return;

        Position position = dialogs.inFront(player);
        if (!remote) {
            service.run(() -> local(player, source, name, position));
            return;
        }
        messages.get().send(player, "model.fetching", "id", source);
        Settings values = settings.get();
        client.fetch(values.apiUrl(), source, name, values.apiTimeoutSeconds(), values.apiMaxBytes())
                .thenAccept(reply -> {
                    if (plugin.isEnabled()) service.run(() -> downloaded(player, source, name, position, reply));
                });
    }

    private boolean free(Player player, String name) {
        if (!DisplayObject.validName(name)) {
            messages.get().send(player, "object.bad-name", "name", name);
            return false;
        }
        if (service.store().get(name) != null || service.store().broken(name)) {
            messages.get().send(player, "object.exists", "name", name);
            return false;
        }
        return true;
    }

    private void local(Player player, String file, String name, Position position) {
        if (!library.exists(file)) {
            messages.get().send(player, "model.no-file", "file", file);
            return;
        }
        library.refresh();
        ModelData data = library.get(file);
        if (data == null) {
            messages.get().send(player, "model.bad-file", "file", file);
            return;
        }
        create(player, name, file, position, data);
    }

    private void downloaded(Player player, String id, String name, Position position, BdeClient.Reply reply) {
        switch (reply.status()) {
            case NOT_FOUND -> messages.get().send(player, "model.not-found", "id", id);
            case RATE_LIMITED -> messages.get().send(player, "model.rate-limited",
                    "seconds", String.valueOf(reply.waitSeconds()));
            case FAILED -> messages.get().send(player, "model.failed", "reason", reply.detail());
            case OK -> store(player, id, name, position, reply.body());
        }
    }

    private void store(Player player, String id, String name, Position position, String json) {
        ModelData data;
        try {
            data = library.parse(json, name);
        } catch (RuntimeException exception) {
            messages.get().send(player, "model.bad-file", "file", id);
            return;
        }
        if (!free(player, name)) return;
        try {
            create(player, name, library.save(name, json), position, data);
        } catch (IOException exception) {
            messages.get().send(player, "model.save-failed");
        }
    }

    private void create(Player player, String name, String file, Position position, ModelData data) {
        if (Math.abs(data.min().y()) > plugin.getConfig().getDouble("create.ground-tolerance", 0.1D)) {
            insert(player, name, file, position, data);
            return;
        }
        service.grounded(ObjectType.MODEL, position, (world, landed) -> insert(player, name, file, landed, data));
    }

    private void insert(Player player, String name, String file, Position position, ModelData data) {
        service.createModel(player, name, file, position, result -> {
            if (result != ObjectStore.Result.OK) return;
            messages.get().send(player, "model.imported", "name", name,
                    "parts", String.valueOf(data.parts().size()),
                    "animations", String.valueOf(data.animations().size()));
            if (data.skipped() > 0) {
                messages.get().send(player, "model.skipped", "skipped", String.valueOf(data.skipped()));
            }
        });
    }
}
