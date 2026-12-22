package dev.luis.asyncDisplay.rig;

import dev.luis.asyncDisplay.npc.Texture;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RigSkinsRetryTest {

    @Test
    void aLoadThatThrowsIsTriedAgainLater(@TempDir Path folder) throws Exception {
        RigSettings settings = RigSettings.read(new YamlConfiguration(), "textures.minecraft.net");
        AtomicInteger reads = new AtomicInteger();
        AtomicLong clock = new AtomicLong(1_000_000L);
        ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
        RigSkins skins = new RigSkins(folder, () -> {
            if (reads.incrementAndGet() == 1) throw new IllegalStateException("boom");
            return settings;
        }, null, clock::get, (key, name) -> {
        }, worker);
        Texture source = new Texture("not-a-skin", "signature");

        skins.parts(source, RigSpec.Model.WIDE, "guide");
        worker.submit(() -> {
        }).get();
        clock.addAndGet(settings.retryMillis() + 1L);
        skins.parts(source, RigSpec.Model.WIDE, "guide");
        worker.submit(() -> {
        }).get();
        skins.close();

        assertTrue(reads.get() > 2);
    }
}
