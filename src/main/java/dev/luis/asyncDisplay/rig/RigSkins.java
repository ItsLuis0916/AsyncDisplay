package dev.luis.asyncDisplay.rig;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.luis.asyncDisplay.npc.LegacySkin;
import dev.luis.asyncDisplay.npc.Texture;
import org.bukkit.configuration.file.YamlConfiguration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

public final class RigSkins implements AutoCloseable {

    public record Parts(Map<Piece, Texture> textures, boolean slim) {
    }

    private record Upload(String hash, byte[] png) {
    }

    private static final class Job {
        private final Texture source;
        private final Map<Piece, String> hashes = new EnumMap<>(Piece.class);
        private boolean slim;
        private volatile Parts ready;
        private volatile long retryAt;
        private volatile String name = "";

        private Job(Texture source) {
            this.source = source;
        }
    }

    private static final String VARIANT = "classic";

    private final Path folder;
    private final Supplier<RigSettings> settings;
    private final MineSkinClient client;
    private final LongSupplier clock;
    private final BiConsumer<String, String> warn;
    private final ScheduledExecutorService worker;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final Map<String, Texture> cache = new ConcurrentHashMap<>();
    private final Set<String> warned = ConcurrentHashMap.newKeySet();
    private final Deque<Upload> queue = new ArrayDeque<>();
    private final Set<String> queued = new HashSet<>();
    private long nextAt;
    private ScheduledFuture<?> pending;

    public RigSkins(Path folder, Supplier<RigSettings> settings, MineSkinClient client, LongSupplier clock,
                    BiConsumer<String, String> warn, ScheduledExecutorService worker) {
        this.folder = folder;
        this.settings = settings;
        this.client = client;
        this.clock = clock;
        this.warn = warn;
        this.worker = worker;
    }

    public Parts parts(Texture source, RigSpec.Model model, String name) {
        if (source == null) return null;
        String key = model.name() + ':' + source.value();
        Job job = jobs.get(key);
        if (job != null && (job.ready != null || clock.getAsLong() < job.retryAt)) return job.ready;
        Job created = new Job(source);
        created.retryAt = Long.MAX_VALUE;
        created.name = name;
        if (job != null && !jobs.replace(key, job, created)) return null;
        if (job == null && jobs.putIfAbsent(key, created) != null) return null;
        submit(() -> {
            try {
                load(created, model, name);
            } catch (RuntimeException exception) {
                created.retryAt = clock.getAsLong() + settings.get().retryMillis();
                throw exception;
            }
        });
        return null;
    }


    private void load(Job job, RigSpec.Model model, String name) {
        URI uri = LegacySkin.source(job.source.value(), settings.get().textureHost());
        byte[] bytes = uri == null ? null : client.download(uri);
        BufferedImage image = null;
        try {
            image = bytes == null ? null : ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException exception) {
            image = null;
        }
        if (!SkinCutter.valid(image)) {
            job.retryAt = clock.getAsLong() + settings.get().retryMillis();
            if (warned.add("skin:" + name)) warn.accept("npc.rig-upload-failed", name);
            return;
        }
        boolean slim = model == RigSpec.Model.SLIM || model == RigSpec.Model.AUTO && slim(job.source.value());
        prepare(job, image, slim);
    }

    public Parts prepare(Texture source, BufferedImage image, boolean slim) {
        Job job = jobs.computeIfAbsent((slim ? "SLIM:" : "WIDE:") + source.value(), ignored -> new Job(source));
        prepare(job, image, slim);
        return job.ready;
    }

    private void prepare(Job job, BufferedImage image, boolean slim) {
        job.slim = slim;
        Map<Piece, BufferedImage> parts = SkinCutter.cut(image, slim);
        boolean uploads = settings.get().uploads();
        for (Map.Entry<Piece, BufferedImage> part : parts.entrySet()) {
            String hash = SkinCutter.hash(part.getValue());
            job.hashes.put(part.getKey(), hash);
            if (!uploads && cached(hash) == null) {
                job.retryAt = clock.getAsLong() + settings.get().retryMillis();
                if (warned.add("key:" + job.source.value())) warn.accept("npc.rig-no-key", job.name);
                return;
            }
        }
        for (Map.Entry<Piece, BufferedImage> part : parts.entrySet()) {
            String hash = job.hashes.get(part.getKey());
            if (cached(hash) == null && queued.add(hash)) {
                queue.add(new Upload(hash, SkinCutter.png(part.getValue())));
            }
        }
        complete(job);
        schedule(0L);
    }

    public long pump() {
        Upload upload = queue.peek();
        if (upload == null) return -1L;
        long now = clock.getAsLong();
        if (now < nextAt) return nextAt - now;
        if (cached(upload.hash()) != null) {
            finish(upload);
            return 0L;
        }
        MineSkinClient.Result result = client.upload(upload.png(), VARIANT);
        nextAt = now + result.waitMillis();
        if (result.ok()) {
            store(upload.hash(), result.texture());
            finish(upload);
        } else if (!result.limited()) {
            queue.poll();
            queue.add(upload);
            if (warned.add("upload:" + upload.hash())) warn.accept("npc.rig-upload-failed", result.error());
        }
        return queue.isEmpty() ? -1L : Math.max(0L, nextAt - now);
    }

    public int queued() {
        return queue.size();
    }

    private void finish(Upload upload) {
        queue.poll();
        queued.remove(upload.hash());
        for (Job job : jobs.values()) {
            if (job.ready == null && job.hashes.containsValue(upload.hash())) complete(job);
        }
    }

    private void complete(Job job) {
        if (job.hashes.isEmpty()) return;
        Map<Piece, Texture> textures = new EnumMap<>(Piece.class);
        textures.put(Piece.HEAD, job.source);
        for (Map.Entry<Piece, String> hash : job.hashes.entrySet()) {
            Texture texture = cache.get(hash.getValue());
            if (texture == null) return;
            textures.put(hash.getKey(), texture);
        }
        job.ready = new Parts(Collections.unmodifiableMap(textures), job.slim);
    }

    private Texture cached(String hash) {
        Texture texture = cache.get(hash);
        if (texture != null) return texture;
        Path file = folder.resolve(hash + ".yml");
        if (!Files.exists(file)) return null;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
        String value = yaml.getString("value");
        if (value == null || value.isBlank()) return null;
        texture = new Texture(value, yaml.getString("signature"));
        cache.put(hash, texture);
        return texture;
    }

    private void store(String hash, Texture texture) {
        cache.put(hash, texture);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("value", texture.value());
        yaml.set("signature", texture.signature());
        yaml.set("uploaded", System.currentTimeMillis());
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(hash + ".yml"), yaml.saveToString(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            warn.accept("npc.rig-upload-failed", hash);
        }
    }

    static boolean slim(String value) {
        try {
            JsonObject skin = JsonParser.parseString(new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
            return skin.has("metadata") && "slim".equalsIgnoreCase(
                    skin.getAsJsonObject("metadata").get("model").getAsString());
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private void submit(Runnable task) {
        if (worker == null || worker.isShutdown()) return;
        worker.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException exception) {
                warn.accept("npc.rig-upload-failed", exception.getClass().getSimpleName());
            }
        });
    }

    private void schedule(long delay) {
        if (worker == null || worker.isShutdown()) return;
        if (pending != null && !pending.isDone()) return;
        pending = worker.schedule(this::drain, Math.max(0L, delay), TimeUnit.MILLISECONDS);
    }

    private void drain() {
        pending = null;
        long wait;
        try {
            wait = pump();
        } catch (RuntimeException exception) {
            wait = settings.get().retryMillis();
        }
        if (wait >= 0L) schedule(wait);
    }

    @Override
    public void close() {
        if (worker != null) worker.shutdownNow();
    }
}
