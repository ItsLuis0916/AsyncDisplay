package dev.luis.asyncDisplay.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.luis.asyncDisplay.npc.Texture;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public final class MineSkinClient {

    public interface Transport {

        record Reply(int status, byte[] body) {
        }

        Reply post(URI uri, Map<String, String> headers, byte[] body) throws IOException, InterruptedException;

        Reply get(URI uri, Map<String, String> headers) throws IOException, InterruptedException;
    }

    public record Result(Texture texture, boolean limited, long waitMillis, String error) {

        public boolean ok() {
            return texture != null;
        }
    }

    public static final class HttpTransport implements Transport, AutoCloseable {

        private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        private final Supplier<RigSettings> settings;

        public HttpTransport(Supplier<RigSettings> settings) {
            this.settings = settings;
        }

        @Override
        public Reply post(URI uri, Map<String, String> headers, byte[] body) throws IOException, InterruptedException {
            HttpRequest.Builder request = builder(uri, headers).POST(HttpRequest.BodyPublishers.ofByteArray(body));
            HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Reply(response.statusCode(), response.body());
        }

        @Override
        public Reply get(URI uri, Map<String, String> headers) throws IOException, InterruptedException {
            HttpResponse<byte[]> response = http.send(builder(uri, headers).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            return new Reply(response.statusCode(), response.body());
        }

        private HttpRequest.Builder builder(URI uri, Map<String, String> headers) {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(settings.get().timeoutSeconds()));
            headers.forEach(builder::header);
            return builder;
        }

        @Override
        public void close() {
            http.shutdownNow();
        }
    }

    private static final int OK = 200;
    private static final int LIMITED = 429;
    private static final String LINE = "\r\n";

    private final Transport transport;
    private final Supplier<RigSettings> settings;

    public MineSkinClient(Transport transport, Supplier<RigSettings> settings) {
        this.transport = transport;
        this.settings = settings;
    }

    public Result upload(byte[] png, String variant) {
        RigSettings config = settings.get();
        if (!config.uploads()) return new Result(null, false, config.retryMillis(), "no-key");
        String boundary = "AsyncDisplay" + UUID.randomUUID().toString().replace("-", "");
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("variant", variant);
        fields.put("visibility", config.visibility());
        fields.put("name", config.uploadName());
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + config.mineSkinKey());
        headers.put("User-Agent", config.userAgent());
        headers.put("Content-Type", "multipart/form-data; boundary=" + boundary);
        try {
            Transport.Reply reply = transport.post(URI.create(config.mineSkinUrl()), headers,
                    multipart(boundary, fields, png));
            return parse(reply, config);
        } catch (IOException | RuntimeException exception) {
            return new Result(null, false, config.retryMillis(), exception.getClass().getSimpleName());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return new Result(null, false, config.retryMillis(), "interrupted");
        }
    }

    public byte[] download(URI uri) {
        Map<String, String> headers = Map.of("User-Agent", settings.get().userAgent());
        try {
            Transport.Reply reply = transport.get(uri, headers);
            return reply.status() == OK ? reply.body() : null;
        } catch (IOException | RuntimeException exception) {
            return null;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    static Result parse(Transport.Reply reply, RigSettings config) {
        JsonObject body = json(reply.body());
        long wait = wait(body);
        if (reply.status() == LIMITED) {
            return new Result(null, true, wait > 0L ? wait : config.limitedDelayMillis(), "rate-limited");
        }
        if (reply.status() == OK && body != null) {
            Texture texture = texture(body);
            if (texture != null) return new Result(texture, false, Math.max(wait, config.minDelayMillis()), null);
        }
        return new Result(null, false, Math.max(wait, config.retryMillis()), error(body, reply.status()));
    }

    private static Texture texture(JsonObject body) {
        try {
            JsonObject data = body.getAsJsonObject("skin").getAsJsonObject("texture").getAsJsonObject("data");
            String value = data.get("value").getAsString();
            JsonElement signature = data.get("signature");
            return value.isBlank() ? null
                    : new Texture(value, signature == null || signature.isJsonNull() ? null : signature.getAsString());
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static long wait(JsonObject body) {
        try {
            JsonObject limit = body == null ? null : body.getAsJsonObject("rateLimit");
            if (limit == null) return 0L;
            if (limit.has("next") && limit.getAsJsonObject("next").has("relative")) {
                return Math.max(0L, limit.getAsJsonObject("next").get("relative").getAsLong());
            }
            if (limit.has("delay") && limit.getAsJsonObject("delay").has("millis")) {
                return Math.max(0L, limit.getAsJsonObject("delay").get("millis").getAsLong());
            }
            return 0L;
        } catch (RuntimeException exception) {
            return 0L;
        }
    }

    private static String error(JsonObject body, int status) {
        try {
            JsonArray errors = body == null ? null : body.getAsJsonArray("errors");
            if (errors != null && !errors.isEmpty()) {
                return errors.get(0).getAsJsonObject().get("code").getAsString();
            }
        } catch (RuntimeException ignored) {
            return String.valueOf(status);
        }
        return String.valueOf(status);
    }

    private static JsonObject json(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            JsonElement element = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            return element.isJsonObject() ? element.getAsJsonObject() : null;
        } catch (JsonParseException exception) {
            return null;
        }
    }

    private static byte[] multipart(String boundary, Map<String, String> fields, byte[] png) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(png.length + 512);
        for (Map.Entry<String, String> field : fields.entrySet()) {
            write(out, "--" + boundary + LINE
                    + "Content-Disposition: form-data; name=\"" + field.getKey() + "\"" + LINE + LINE
                    + field.getValue() + LINE);
        }
        write(out, "--" + boundary + LINE
                + "Content-Disposition: form-data; name=\"file\"; filename=\"skin.png\"" + LINE
                + "Content-Type: image/png" + LINE + LINE);
        out.write(png);
        write(out, LINE + "--" + boundary + "--" + LINE);
        return out.toByteArray();
    }

    private static void write(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.UTF_8));
    }
}
