package dev.luis.asyncDisplay.api;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Entry point for other plugins. Get it with {@link #get()} or from Bukkit's ServicesManager.
 * Every method may be called from any thread.
 */
public interface AsyncDisplayAPI {

    /**
     * @throws IllegalStateException when AsyncDisplay is not enabled
     */
    static AsyncDisplayAPI get() {
        AsyncDisplayAPI api = Bukkit.getServicesManager().load(AsyncDisplayAPI.class);
        if (api == null) throw new IllegalStateException("AsyncDisplay is not enabled");
        return api;
    }

    /**
     * A snapshot of the object with this name, saved or temporary.
     */
    Optional<Display> find(String name);

    /**
     * Snapshots of every loaded object.
     */
    List<Display> all();

    /**
     * Creates an object that is saved to {@code objects/<name>.yml}, exactly like one made in the editor.
     * The future completes on AsyncDisplay's file thread and fails with {@link DisplayException}.
     *
     * @param name  lowercase letters, digits, {@code _} and {@code -}, at most 48 characters
     * @param setup fills in text, style, skin and so on; runs on the calling thread
     */
    CompletableFuture<Display> create(DisplayKind kind, String name, Location at, Consumer<Changes> setup);

    /**
     * Creates an object that lives in memory only: never written to disk, gone on restart,
     * not editable in the editor, and removed when {@code owner} disables.
     * Shown from the next render tick.
     *
     * @param viewers the only players who see it, or {@code null} for everyone
     * @throws DisplayException when the name is taken or a value is invalid
     */
    Display createTemporary(Plugin owner, DisplayKind kind, String name, Location at, Collection<UUID> viewers,
                            Consumer<Changes> setup);
}
