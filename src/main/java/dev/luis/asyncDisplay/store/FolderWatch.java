package dev.luis.asyncDisplay.store;

import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.List;
import java.util.function.LongSupplier;

public final class FolderWatch implements AutoCloseable {

    private final WatchService service;
    private final LongSupplier clock;
    private final LongSupplier fullMillis;
    private long lastFull = Long.MIN_VALUE;

    public FolderWatch(List<Path> folders, LongSupplier clock, LongSupplier fullMillis) {
        this.clock = clock;
        this.fullMillis = fullMillis;
        this.service = open(folders);
    }

    private static WatchService open(List<Path> folders) {
        WatchService opened = null;
        try {
            opened = FileSystems.getDefault().newWatchService();
            for (Path folder : folders) {
                if (!Files.isDirectory(folder)) continue;
                folder.register(opened, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY,
                        StandardWatchEventKinds.ENTRY_DELETE);
            }
            return opened;
        } catch (IOException | UnsupportedOperationException exception) {
            if (opened != null) {
                try {
                    opened.close();
                } catch (IOException ignored) {
                    return null;
                }
            }
            return null;
        }
    }

    public synchronized boolean due() {
        long now = clock.getAsLong();
        if (service == null || lastFull == Long.MIN_VALUE || now - lastFull >= fullMillis.getAsLong()) {
            drain();
            lastFull = now;
            return true;
        }
        return drain();
    }

    private boolean drain() {
        if (service == null) return true;
        boolean changed = false;
        try {
            WatchKey key;
            while ((key = service.poll()) != null) {
                if (!key.pollEvents().isEmpty()) changed = true;
                if (!key.reset()) changed = true;
            }
        } catch (ClosedWatchServiceException exception) {
            return true;
        }
        return changed;
    }

    @Override
    public synchronized void close() {
        if (service == null) return;
        try {
            service.close();
        } catch (IOException ignored) {
            lastFull = Long.MIN_VALUE;
        }
    }
}
