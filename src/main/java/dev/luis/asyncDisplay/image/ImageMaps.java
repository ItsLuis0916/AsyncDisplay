package dev.luis.asyncDisplay.image;

import org.bukkit.configuration.ConfigurationSection;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.stream.Stream;

public final class ImageMaps {

    public record Tiles(int width, int height, int[] ids, List<byte[]> pixels) {
    }

    public static final class Failure extends RuntimeException {
        private final String key;
        private final String value;

        public Failure(String key, String value) {
            super(key, null, false, false);
            this.key = key;
            this.value = value;
        }

        public String key() {
            return key;
        }

        public String value() {
            return value;
        }
    }

    private static final Set<String> TYPES = Set.of("png", "jpg", "jpeg", "gif", "bmp");

    private static final int DOWNLOADS = 4;

    private final Path folder;
    private final int maxBlocks;
    private final int maxSide;
    private final long maxBytes;
    private final boolean urls;
    private final Duration timeout;
    private final AtomicInteger nextId;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Set<Integer>> sent = new ConcurrentHashMap<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "AsyncDisplay-images");
        thread.setDaemon(true);
        return thread;
    });
    private final ExecutorService downloads = Executors.newFixedThreadPool(DOWNLOADS, task -> {
        Thread thread = new Thread(task, "AsyncDisplay-image-download");
        thread.setDaemon(true);
        return thread;
    });
    private final BiConsumer<String, Failure> failed;
    private final Map<String, Retry> failures = new ConcurrentHashMap<>();
    private final long retryMillis;
    private final long retryMaxMillis;
    private final LongSupplier clock;

    private record Cached(String stamp, CompletableFuture<Tiles> tiles) {
    }

    private record Retry(int attempts, long at) {
    }

    public ImageMaps(Path folder, ConfigurationSection config, BiConsumer<String, Failure> failed) {
        this(folder, config, failed, System::currentTimeMillis);
    }

    ImageMaps(Path folder, ConfigurationSection config, BiConsumer<String, Failure> failed, LongSupplier clock) {
        this.folder = folder;
        this.failed = failed;
        this.clock = clock;
        this.retryMillis = Math.max(0L, config.getLong("images.retry-seconds", 30L)) * 1000L;
        this.retryMaxMillis = Math.max(retryMillis, config.getLong("images.retry-max-seconds", 600L) * 1000L);
        this.maxBlocks = Math.max(1, config.getInt("images.max-blocks", 8));
        this.maxSide = Math.max(128, config.getInt("images.max-source-pixels", 4096));
        this.maxBytes = Math.max(1L, config.getLong("images.max-download-kb", 4096L)) * 1024L;
        this.urls = config.getBoolean("images.allow-urls", true);
        this.timeout = Duration.ofSeconds(Math.max(1L, config.getLong("images.download-timeout-seconds", 10L)));
        this.nextId = new AtomicInteger(config.getInt("images.map-id-start", 1_000_000_000));
    }

    public boolean due(ImageSpec wanted) {
        String key = wanted.limit(maxBlocks).key();
        Retry retry = failures.get(key);
        if (retry == null) {
            Cached other = cache.get(key);
            return other != null && !other.tiles().isCompletedExceptionally();
        }
        return retryMillis > 0L
                && clock.getAsLong() - retry.at() >= wait(retry.attempts(), retryMillis, retryMaxMillis);
    }

    static long wait(int attempts, long base, long max) {
        return Math.min(max, base << Math.min(Math.max(0, attempts - 1), 20));
    }

    public int maxBlocks() {
        return maxBlocks;
    }

    public static List<String> files(Path folder) {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> found = Files.list(folder)) {
            return found.filter(Files::isRegularFile).map(path -> path.getFileName().toString())
                    .filter(ImageMaps::supported).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        } catch (IOException exception) {
            return List.of();
        }
    }

    static boolean supported(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && TYPES.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    public CompletableFuture<Tiles> load(String object, ImageSpec wanted) {
        ImageSpec spec = wanted.limit(maxBlocks);
        String stamp = spec.source() == ImageSpec.Source.FILE ? stamp(spec.file()) : "";
        return cache.compute(spec.key(), (key, before) -> before != null && before.stamp().equals(stamp)
                && !before.tiles().isCompletedExceptionally() ? before
                : new Cached(stamp, CompletableFuture.supplyAsync(() -> attempt(object, key, spec),
                        spec.source() == ImageSpec.Source.URL ? downloads : worker))).tiles();
    }

    private String stamp(String name) {
        try {
            BasicFileAttributes found = Files.readAttributes(folder.resolve(name), BasicFileAttributes.class);
            return found.lastModifiedTime().toMillis() + "/" + found.size();
        } catch (IOException | InvalidPathException exception) {
            return "";
        }
    }

    private Tiles attempt(String object, String key, ImageSpec spec) {
        try {
            Tiles tiles = build(spec);
            failures.remove(key);
            return tiles;
        } catch (RuntimeException | Error error) {
            Retry before = failures.get(key);
            int attempts = before == null ? 1 : before.attempts() + 1;
            failures.put(key, new Retry(attempts, clock.getAsLong()));
            if (attempts == 1 && !downloads.isShutdown()) {
                failed.accept(object, error instanceof Failure failure ? failure
                        : new Failure("image.unreadable", String.valueOf(error.getMessage())));
            }
            throw error;
        }
    }

    private Tiles build(ImageSpec spec) {
        int width = spec.width() * MapColors.SIZE;
        int height = spec.height() * MapColors.SIZE;
        int[] argb = switch (spec.source()) {
            case QR -> qr(spec.qr(), width, height);
            case URL, FILE -> fit(read(spec), width, height);
            case NONE -> throw new Failure("image.missing", "");
        };
        byte[] pixels = MapColors.convert(argb, width, height, spec.dither() && spec.source() != ImageSpec.Source.QR);
        List<byte[]> tiles = MapColors.tiles(pixels, spec.width(), spec.height());
        int[] ids = new int[tiles.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = nextId.getAndIncrement();
        return new Tiles(spec.width(), spec.height(), ids, tiles);
    }

    static int[] qr(String text, int width, int height) {
        boolean[][] modules = QrCode.encode(text);
        if (modules == null) throw new Failure("image.qr-too-long", "");
        int quiet = 4;
        int span = modules.length + quiet * 2;
        int side = Math.min(width, height);
        int unit = Math.max(1, side / span);
        int left = (width - modules.length * unit) / 2;
        int top = (height - modules.length * unit) / 2;
        int[] argb = new int[width * height];
        Arrays.fill(argb, 0xFFFFFFFF);
        for (int y = 0; y < modules.length; y++) {
            for (int x = 0; x < modules.length; x++) {
                if (!modules[y][x]) continue;
                for (int dy = 0; dy < unit; dy++) {
                    int row = (top + y * unit + dy) * width + left + x * unit;
                    Arrays.fill(argb, row, row + unit, 0xFF000000);
                }
            }
        }
        return argb;
    }

    private BufferedImage read(ImageSpec spec) {
        byte[] bytes = spec.source() == ImageSpec.Source.URL ? download(spec.url()) : file(spec.file());
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = input == null ? null : ImageIO.getImageReaders(input);
            if (readers == null || !readers.hasNext()) throw new Failure("image.unreadable", label(spec));
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (reader.getWidth(0) > maxSide || reader.getHeight(0) > maxSide) {
                    throw new Failure("image.too-large", reader.getWidth(0) + "x" + reader.getHeight(0));
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new Failure("image.unreadable", label(spec));
        }
    }

    private static String label(ImageSpec spec) {
        return spec.source() == ImageSpec.Source.URL ? spec.url() : spec.file();
    }

    private byte[] file(String name) {
        Path base = folder.toAbsolutePath().normalize();
        Path path = base.resolve(name).normalize();
        if (!path.startsWith(base) || !supported(name) || !Files.isRegularFile(path)) {
            throw new Failure("image.missing", name);
        }
        try {
            if (Files.size(path) > maxBytes) throw new Failure("image.too-large", name);
            return Files.readAllBytes(path);
        } catch (IOException exception) {
            throw new Failure("image.missing", name);
        }
    }

    private byte[] download(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new Failure("image.bad-url", url);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!urls || !scheme.equals("https") && !scheme.equals("http")) throw new Failure("image.bad-url", url);
        HttpClient client = HttpClient.newBuilder().connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpRequest request = HttpRequest.newBuilder(uri).header("User-Agent", "AsyncDisplay").GET().build();
        CompletableFuture<HttpResponse<byte[]>> pending = client.sendAsync(request,
                info -> info.statusCode() / 100 == 2 ? capped(url)
                        : HttpResponse.BodySubscribers.replacing(new byte[0]));
        try {
            HttpResponse<byte[]> response = pending.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (response.statusCode() / 100 != 2) throw new Failure("image.download-failed", url);
            return response.body();
        } catch (ExecutionException exception) {
            for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof Failure failure) throw failure;
            }
            throw new Failure("image.download-failed", url);
        } catch (TimeoutException exception) {
            pending.cancel(true);
            throw new Failure("image.download-failed", url);
        } catch (InterruptedException exception) {
            pending.cancel(true);
            Thread.currentThread().interrupt();
            throw new Failure("image.download-failed", url);
        }
    }

    private HttpResponse.BodySubscriber<byte[]> capped(String url) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        return HttpResponse.BodySubscribers.mapping(HttpResponse.BodySubscribers.ofByteArrayConsumer(chunk ->
                chunk.ifPresent(part -> {
                    if (bytes.size() + (long) part.length > maxBytes) throw new Failure("image.too-large", url);
                    bytes.writeBytes(part);
                })), done -> bytes.toByteArray());
    }

    static int[] fit(BufferedImage source, int width, int height) {
        double ratio = Math.min((double) width / source.getWidth(), (double) height / source.getHeight());
        int w = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int h = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        Image scaled = ratio < 1.0D ? source.getScaledInstance(w, h, Image.SCALE_AREA_AVERAGING) : source;
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(scaled, (width - w) / 2, (height - h) / 2, w, h, null);
        } finally {
            graphics.dispose();
        }
        return canvas.getRGB(0, 0, width, height, null, 0, width);
    }

    public boolean mark(UUID viewer, int id) {
        return sent.computeIfAbsent(viewer, ignored -> ConcurrentHashMap.newKeySet()).add(id);
    }

    public void forget(UUID viewer) {
        sent.remove(viewer);
    }

    public void shutdown() {
        downloads.shutdownNow();
        worker.shutdownNow();
        cache.clear();
        sent.clear();
    }
}
