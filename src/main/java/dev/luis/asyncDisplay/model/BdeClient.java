package dev.luis.asyncDisplay.model;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public final class BdeClient implements AutoCloseable {

    public enum Status {
        OK,
        NOT_FOUND,
        RATE_LIMITED,
        FAILED
    }

    public record Reply(Status status, String body, long waitSeconds, String detail) {
    }

    private static final Pattern ID = Pattern.compile("\\d{6}");
    private static final long DEFAULT_WAIT = 60L;
    private static final long MAX_WAIT = 3600L;
    private static final int CONNECT_SECONDS = 10;

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(CONNECT_SECONDS))
            .build();

    private volatile long blockedUntil;

    public static boolean isId(String raw) {
        return raw != null && ID.matcher(raw).matches();
    }

    public CompletableFuture<Reply> fetch(String url, String id, String tag, int timeoutSeconds, int maxBytes) {
        long wait = (blockedUntil - System.currentTimeMillis() + 999L) / 1000L;
        if (wait > 0L) return CompletableFuture.completedFuture(new Reply(Status.RATE_LIMITED, null, wait, ""));
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url + "?id=" + id + "&tag="
                            + URLEncoder.encode(tag, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("User-Agent", "AsyncDisplay")
                    .GET()
                    .build();
        } catch (IllegalArgumentException exception) {
            return CompletableFuture.completedFuture(new Reply(Status.FAILED, null, 0L, "url"));
        }
        CompletableFuture<HttpResponse<byte[]>> pending = http.sendAsync(request,
                info -> info.statusCode() == 200 ? capped(maxBytes)
                        : HttpResponse.BodySubscribers.replacing(new byte[0]));
        return pending.copy()
                .orTimeout(timeoutSeconds, TimeUnit.SECONDS)
                .whenComplete((response, error) -> pending.cancel(true))
                .thenApply(this::reply)
                .exceptionally(BdeClient::failed);
    }

    private static HttpResponse.BodySubscriber<byte[]> capped(int maxBytes) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        return HttpResponse.BodySubscribers.mapping(HttpResponse.BodySubscribers.ofByteArrayConsumer(chunk ->
                chunk.ifPresent(part -> {
                    if (bytes.size() + (long) part.length > maxBytes) throw new TooLarge();
                    bytes.writeBytes(part);
                })), done -> bytes.toByteArray());
    }

    private static Reply failed(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof TooLarge) return new Reply(Status.FAILED, null, 0L, "size");
        }
        Throwable root = error.getCause() == null ? error : error.getCause();
        return new Reply(Status.FAILED, null, 0L, root.getClass().getSimpleName());
    }

    private static final class TooLarge extends RuntimeException {
    }

    private Reply reply(HttpResponse<byte[]> response) {
        int code = response.statusCode();
        if (code == 429) {
            long wait = response.headers().firstValue("Retry-After").map(BdeClient::seconds).orElse(DEFAULT_WAIT);
            blockedUntil = System.currentTimeMillis() + wait * 1000L;
            return new Reply(Status.RATE_LIMITED, null, wait, "");
        }
        if (code == 404) return new Reply(Status.NOT_FOUND, null, 0L, "");
        if (code != 200) return new Reply(Status.FAILED, null, 0L, "HTTP " + code);
        return new Reply(Status.OK, new String(response.body(), StandardCharsets.UTF_8), 0L, "");
    }

    private static long seconds(String raw) {
        try {
            return Math.max(1L, Math.min(MAX_WAIT, Long.parseLong(raw.trim())));
        } catch (NumberFormatException exception) {
            return DEFAULT_WAIT;
        }
    }

    @Override
    public void close() {
        http.shutdownNow();
    }
}
