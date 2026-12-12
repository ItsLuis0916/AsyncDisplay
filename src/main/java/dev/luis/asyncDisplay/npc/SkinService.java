package dev.luis.asyncDisplay.npc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.luis.asyncDisplay.config.Settings;
import org.bukkit.configuration.file.YamlConfiguration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class SkinService implements AutoCloseable {

    private record Entry(Texture texture, long refreshAt, boolean loading) {
    }

    private record Hat(boolean bare, long retryAt) {
    }

    private static final String AGENT = "AsyncDisplay";
    private static final long HOUR = 3_600_000L;
    private static final long MINUTE = 60_000L;
    private static final int OK = 200;
    private static final int NOT_FOUND = 404;
    private static final int LIMITED = 429;

    private static final class Refused extends IOException {
        private final String key;

        private Refused(String key) {
            this.key = key;
        }
    }

    private final Path folder;
    private final Supplier<Settings> settings;
    private final BiConsumer<String, String> failure;
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();
    private final Map<String, Hat> hats = new ConcurrentHashMap<>();
    private final Set<String> quiet = ConcurrentHashMap.newKeySet();
    private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "AsyncDisplay-Skins");
        thread.setDaemon(true);
        return thread;
    });

    public SkinService(Path folder, Supplier<Settings> settings, BiConsumer<String, String> failure) {
        this.folder = folder;
        this.settings = settings;
        this.failure = failure;
    }

    public Texture get(SkinSource source) {
        if (!source.loadable()) return null;
        String key = source.key();
        Entry entry = cache.get(key);
        if (entry != null && (entry.loading() || System.currentTimeMillis() < entry.refreshAt())) return entry.texture();
        Texture old = entry == null ? null : entry.texture();
        cache.put(key, new Entry(old, 0L, true));
        if (!io.isShutdown()) io.execute(() -> load(source, old));
        return old;
    }

    public Boolean state(SkinSource source) {
        if (get(source) != null) return true;
        Entry entry = cache.get(source.key());
        return entry != null && entry.loading() ? null : false;
    }

    public void whenLoaded(SkinSource source, Consumer<Boolean> then) {
        get(source);
        if (io.isShutdown()) return;
        io.execute(() -> {
            Entry entry = cache.get(source.key());
            then.accept(entry != null && entry.texture() != null);
        });
    }

    public void quietly(SkinSource source, Consumer<Boolean> then) {
        quiet.add(source.key());
        whenLoaded(source, then);
    }

    public boolean bareHead(Texture texture) {
        Hat hat = hats.get(texture.value());
        if (hat != null && System.currentTimeMillis() < hat.retryAt()) return hat.bare();
        hats.put(texture.value(), new Hat(false, Long.MAX_VALUE));
        if (!io.isShutdown()) io.execute(() -> inspect(texture.value()));
        return false;
    }

    private void inspect(String value) {
        URI source = LegacySkin.source(value, settings.get().skinTextureHost());
        if (source == null) return;
        try {
            HttpResponse<byte[]> response = http.send(request(source.toString()).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            BufferedImage image = response.statusCode() == OK
                    ? ImageIO.read(new ByteArrayInputStream(response.body())) : null;
            hats.put(value, image == null ? retry() : new Hat(LegacySkin.hidesHat(image), Long.MAX_VALUE));
        } catch (IOException | RuntimeException exception) {
            hats.put(value, retry());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private Hat retry() {
        return new Hat(false, System.currentTimeMillis() + settings.get().skinRetryMinutes() * MINUTE);
    }

    public void warn(String message, String name) {
        failure.accept(message, name);
    }

    public void forgetFailures() {
        cache.values().removeIf(entry -> !entry.loading() && entry.texture() == null);
    }

    private void load(SkinSource source, Texture old) {
        String key = source.key();
        long ttl = settings.get().skinCacheHours() * HOUR;
        Texture stale = old;
        try {
            Path file = folder.resolve(hash(key) + ".yml");
            if (Files.exists(file)) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file.toFile());
                String value = yaml.getString("value");
                long fetched = yaml.getLong("fetched");
                if (value != null) {
                    stale = new Texture(value, yaml.getString("signature"));
                    if (System.currentTimeMillis() - fetched < ttl) {
                        cache.put(key, new Entry(stale, fetched + ttl, false));
                        return;
                    }
                }
            }
            if (source.needsKey() && settings.get().mineSkinKey().isBlank()) {
                failed(key, stale, "npc.skin-failed", source.value());
                return;
            }
            Texture texture = switch (source.type()) {
                case URL -> url(source.value());
                case MINESKIN -> stored(source.value());
                default -> name(source.value());
            };
            if (texture == null) {
                failed(key, stale, "npc.skin-failed", source.value());
                return;
            }
            long now = System.currentTimeMillis();
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("source", source.value());
            yaml.set("value", texture.value());
            yaml.set("signature", texture.signature());
            yaml.set("fetched", now);
            Files.createDirectories(folder);
            Files.writeString(file, yaml.saveToString());
            cache.put(key, new Entry(texture, now + ttl, false));
        } catch (Refused refused) {
            failed(key, stale, refused.key, source.value());
        } catch (IOException | RuntimeException exception) {
            failed(key, stale, "npc.skin-failed", source.value());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void failed(String key, Texture stale, String message, String source) {
        cache.put(key, new Entry(stale, System.currentTimeMillis() + settings.get().skinRetryMinutes() * MINUTE, false));
        if (stale == null && !quiet.contains(key)) failure.accept(message, source);
    }

    private Texture name(String name) throws IOException, InterruptedException {
        HttpResponse<String> found = send(request(settings.get().skinProfileUrl() + name).GET().build());
        if (found.statusCode() != OK && found.statusCode() != NOT_FOUND) {
            found = send(request(settings.get().skinFallbackUrl() + name).GET().build());
        }
        if (found.statusCode() == NOT_FOUND) throw new Refused("npc.skin-unknown");
        if (found.statusCode() == LIMITED) throw new Refused("npc.skin-busy");
        JsonObject profile = json(found);
        if (profile == null || !profile.has("id")) return null;
        HttpResponse<String> reply = send(request(settings.get().skinSessionUrl() + profile.get("id").getAsString()
                + "?unsigned=false").GET().build());
        if (reply.statusCode() == LIMITED) throw new Refused("npc.skin-busy");
        JsonObject session = json(reply);
        if (session == null || !session.has("properties")) return null;
        for (JsonElement element : session.getAsJsonArray("properties")) {
            JsonObject property = element.getAsJsonObject();
            if (property.get("name").getAsString().equals("textures")) return texture(property);
        }
        return null;
    }

    private Texture url(String url) throws IOException, InterruptedException {
        JsonObject body = new JsonObject();
        body.addProperty("url", url);
        body.addProperty("visibility", "unlisted");
        JsonObject reply = json(send(request(settings.get().mineSkinUrl())
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + settings.get().mineSkinKey())
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build()));
        if (reply == null || !reply.has("skin")) return null;
        return texture(reply.getAsJsonObject("skin").getAsJsonObject("texture").getAsJsonObject("data"));
    }

    private Texture stored(String id) throws IOException, InterruptedException {
        HttpResponse<String> reply = send(request(settings.get().mineSkinSkinUrl() + id)
                .header("Authorization", "Bearer " + settings.get().mineSkinKey()).GET().build());
        if (reply.statusCode() == NOT_FOUND) throw new Refused("npc.skin-unknown");
        if (reply.statusCode() == LIMITED) throw new Refused("npc.skin-busy");
        JsonObject body = json(reply);
        if (body == null || !body.has("skin")) return null;
        return texture(body.getAsJsonObject("skin").getAsJsonObject("texture").getAsJsonObject("data"));
    }

    private static Texture texture(JsonObject data) {
        return new Texture(data.get("value").getAsString(),
                data.has("signature") ? data.get("signature").getAsString() : null);
    }

    private HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(settings.get().skinTimeoutSeconds()))
                .header("User-Agent", AGENT);
    }

    private HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException {
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static JsonObject json(HttpResponse<String> response) {
        if (response.statusCode() != OK) return null;
        try {
            JsonElement element = JsonParser.parseString(response.body());
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (JsonParseException exception) {
            return null;
        }
    }

    public static String cacheName(SkinSource source) {
        return hash(source.key());
    }

    private static String hash(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8)), 0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Override
    public void close() {
        io.shutdownNow();
        http.shutdownNow();
    }
}
