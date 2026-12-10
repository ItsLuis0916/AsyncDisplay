package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.animation.Easing;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.rig.Bone;
import dev.luis.asyncDisplay.rig.Clip;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import dev.luis.asyncDisplay.rig.MineSkinClient;
import dev.luis.asyncDisplay.rig.Piece;
import dev.luis.asyncDisplay.rig.RigMath;
import dev.luis.asyncDisplay.rig.RigPose;
import dev.luis.asyncDisplay.rig.RigSettings;
import dev.luis.asyncDisplay.rig.RigSkins;
import dev.luis.asyncDisplay.rig.SkinCutter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RigTest {

    private static final RigMath.Head HEAD = new RigMath.Head(0.5F, -0.25F, 180.0F);
    private static final float CLOSE = 1.0E-4F;

    private static BufferedImage skin(int height) {
        BufferedImage image = new BufferedImage(64, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < 64; x++) image.setRGB(x, y, color(x, y));
        }
        return image;
    }

    private static int color(int x, int y) {
        return 0xFF000000 | x << 16 | y << 8 | 1;
    }

    @Test
    void skinIsCutIntoTenPartSkinsWithOverlayInTheHatLayer() {
        Map<Piece, BufferedImage> parts = SkinCutter.cut(skin(64), false);
        assertEquals(10, parts.size());
        assertFalse(parts.containsKey(Piece.HEAD));

        BufferedImage upper = parts.get(Piece.RIGHT_ARM_UPPER);
        assertEquals(color(44, 20), upper.getRGB(8, 8));
        assertEquals(color(47, 25), upper.getRGB(15, 15));
        assertEquals(color(40, 20), upper.getRGB(0, 8));
        assertEquals(color(44, 16), upper.getRGB(8, 0));
        assertEquals(color(44, 36), upper.getRGB(40, 8));
        assertEquals(color(44, 32), upper.getRGB(40, 0));
        assertEquals(0, upper.getRGB(48, 0) >>> 24);

        BufferedImage lower = parts.get(Piece.RIGHT_ARM_LOWER);
        assertEquals(color(44, 26), lower.getRGB(8, 8));
        assertEquals(0, lower.getRGB(40, 0) >>> 24);
        assertEquals(color(48, 32), lower.getRGB(48, 0));

        BufferedImage body = parts.get(Piece.BODY_UPPER);
        assertEquals(color(20, 20), body.getRGB(8, 8));
        assertEquals(color(20, 36), body.getRGB(40, 8));

        BufferedImage leftLeg = parts.get(Piece.LEFT_LEG_LOWER);
        assertEquals(color(20, 58), leftLeg.getRGB(8, 8));
        assertEquals(color(4, 58), leftLeg.getRGB(40, 8));
    }

    @Test
    void slimArmsAreStretchedFromThreePixels() {
        BufferedImage upper = SkinCutter.part(skin(64), Piece.RIGHT_ARM_UPPER, true);
        assertEquals(color(44, 20), upper.getRGB(8, 8));
        assertEquals(color(46, 25), upper.getRGB(15, 15));
        assertEquals(color(47, 20), upper.getRGB(16, 8));
    }

    @Test
    void legacySkinsMirrorTheRightLimbsAndHaveNoOverlay() {
        BufferedImage legacy = skin(32);
        assertTrue(SkinCutter.legacy(legacy));
        assertTrue(SkinCutter.valid(legacy));
        assertFalse(SkinCutter.valid(new BufferedImage(64, 48, BufferedImage.TYPE_INT_ARGB)));

        BufferedImage left = SkinCutter.part(legacy, Piece.LEFT_ARM_UPPER, false);
        assertEquals(color(47, 20), left.getRGB(8, 8));
        assertEquals(color(44, 20), left.getRGB(15, 8));
        assertEquals(color(43, 20), left.getRGB(16, 8));
        assertEquals(color(51, 20), left.getRGB(0, 8));
        for (int y = 0; y < 16; y++) {
            for (int x = 32; x < 64; x++) assertEquals(0, left.getRGB(x, y) >>> 24);
        }
        BufferedImage right = SkinCutter.part(legacy, Piece.RIGHT_ARM_UPPER, false);
        assertEquals(color(44, 20), right.getRGB(8, 8));
        assertEquals(SkinCutter.hash(right), SkinCutter.hash(SkinCutter.part(legacy, Piece.RIGHT_ARM_UPPER, false)));
    }

    private static Vector3f[] bounds(RigMath.Placement placement) {
        Vector3f low = new Vector3f(Float.MAX_VALUE);
        Vector3f high = new Vector3f(-Float.MAX_VALUE);
        Matrix4f matrix = new Matrix4f().translate(placement.translation()).rotate(placement.rotation())
                .scale(placement.scale());
        for (int corner = 0; corner < 8; corner++) {
            Vector3f point = matrix.transformPosition(new Vector3f(
                    (corner & 1) == 0 ? -0.25F : 0.25F,
                    (corner & 2) == 0 ? -0.5F : 0.0F,
                    (corner & 4) == 0 ? -0.25F : 0.25F));
            low.min(point);
            high.max(point);
        }
        return new Vector3f[]{low, high};
    }

    private static Vector3f center(RigMath.Placement placement) {
        Vector3f[] box = bounds(placement);
        return new Vector3f(box[0]).add(box[1]).mul(0.5F);
    }

    private static void near(Vector3f expected, Vector3f actual) {
        assertEquals(expected.x, actual.x, CLOSE, "x " + actual);
        assertEquals(expected.y, actual.y, CLOSE, "y " + actual);
        assertEquals(expected.z, actual.z, CLOSE, "z " + actual);
    }

    @Test
    void restPoseFillsEveryBodyPartBox() {
        for (boolean slim : new boolean[]{false, true}) {
            Matrix4f[] bones = RigMath.bones(new RigPose(), 0.0F);
            for (Piece piece : Piece.values()) {
                Vector3f[] box = bounds(RigMath.place(piece, slim, bones, 1.0F, HEAD));
                Vector3f center = piece.center(slim).div(16.0F);
                Vector3f half = piece.size(slim).div(32.0F);
                near(new Vector3f(center).sub(half), box[0]);
                near(new Vector3f(center).add(half), box[1]);
            }
        }
        near(new Vector3f(-6.0F, 21.0F, 0.0F), Piece.RIGHT_ARM_UPPER.center(false));
        near(new Vector3f(5.5F, 21.0F, 0.0F), Piece.LEFT_ARM_UPPER.center(true));
        near(new Vector3f(2.0F, 3.0F, 0.0F), Piece.LEFT_LEG_LOWER.center(false));
    }

    @Test
    void jointsTurnAroundTheirPivotAndCarryChildren() {
        Matrix4f[] arm = RigMath.bones(new RigPose().rotate(Bone.RIGHT_ARM, -90.0F, 0.0F, 0.0F), 0.0F);
        near(new Vector3f(-6.0F, 22.0F, 7.0F).div(16.0F),
                center(RigMath.place(Piece.RIGHT_ARM_LOWER, false, arm, 1.0F, HEAD)));
        near(new Vector3f(-6.0F, 22.0F, 1.0F).div(16.0F),
                center(RigMath.place(Piece.RIGHT_ARM_UPPER, false, arm, 1.0F, HEAD)));

        Matrix4f[] bow = RigMath.bones(new RigPose().rotate(Bone.BODY, 90.0F, 0.0F, 0.0F), 0.0F);
        near(new Vector3f(0.0F, 12.0F, 16.0F).div(16.0F), center(RigMath.place(Piece.HEAD, false, bow, 1.0F, HEAD)));
        near(new Vector3f(-2.0F, 9.0F, 0.0F).div(16.0F),
                center(RigMath.place(Piece.RIGHT_LEG_UPPER, false, bow, 1.0F, HEAD)));

        Matrix4f[] turned = RigMath.bones(new RigPose(), 90.0F);
        near(new Vector3f(0.0F, 21.0F, -6.0F).div(16.0F),
                center(RigMath.place(Piece.RIGHT_ARM_UPPER, false, turned, 1.0F, HEAD)));
        near(new Vector3f(-12.0F, 42.0F, 0.0F).div(16.0F),
                center(RigMath.place(Piece.RIGHT_ARM_UPPER, false, RigMath.bones(new RigPose(), 0.0F), 2.0F, HEAD)));

        Matrix4f[] lowered = RigMath.bones(new RigPose().move(0.0F, -10.0F, 0.0F), 0.0F);
        near(new Vector3f(0.0F, 18.0F, 0.0F).div(16.0F), center(RigMath.place(Piece.HEAD, false, lowered, 1.0F, HEAD)));
    }

    @Test
    void placementChangeDetection() {
        Matrix4f[] bones = RigMath.bones(new RigPose(), 0.0F);
        RigMath.Placement a = RigMath.place(Piece.HEAD, false, bones, 1.0F, HEAD);
        RigMath.Placement b = RigMath.place(Piece.HEAD, false, bones, 1.0F, HEAD);
        assertTrue(a.near(b, 0.001F));
        assertFalse(a.near(null, 0.001F));
        RigMath.Placement turned = RigMath.place(Piece.HEAD, false,
                RigMath.bones(new RigPose().rotate(Bone.HEAD, 0.0F, 30.0F, 0.0F), 0.0F), 1.0F, HEAD);
        assertFalse(a.near(turned, 0.001F));
    }

    private static Clip clip(String yaml) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return Clip.read("test", config, Easing.LINEAR, "swing");
    }

    @Test
    void keyframesInterpolateHoldAndReset() throws InvalidConfigurationException {
        Clip clip = clip("""
                length: 20
                bones:
                  right-arm:
                    - { at: 0, rotate: [ 0, 0, 0 ] }
                    - { at: 10, rotate: [ -90, 20, 0 ] }
                """);
        assertEquals(-45.0F, clip.sample(5, new RigPose()).x(Bone.RIGHT_ARM), CLOSE);
        assertEquals(10.0F, clip.sample(5, new RigPose()).y(Bone.RIGHT_ARM), CLOSE);
        assertEquals(-90.0F, clip.sample(15, new RigPose()).x(Bone.RIGHT_ARM), CLOSE);
        assertFalse(clip.done(19));
        assertTrue(clip.done(20));
        assertTrue(clip.sample(20, new RigPose()).rest());
        assertTrue(clip.sample(-1, new RigPose()).rest());
        assertEquals("swing", clip.fallback());
    }

    @Test
    void loopingClipsWrapAndEaseBackToTheStart() throws InvalidConfigurationException {
        Clip clip = clip("""
                length: 20
                loop: true
                bones:
                  head:
                    - { at: 10, rotate: [ 10, 0, 0 ] }
                  root:
                    - { at: 0, move: [ 0, 0, 0 ] }
                    - { at: 10, move: [ 0, -4, 0 ], ease: EASE_IN }
                """);
        assertTrue(clip.loop());
        assertFalse(clip.done(500));
        assertEquals(5.0F, clip.sample(5, new RigPose()).x(Bone.HEAD), CLOSE);
        assertEquals(5.0F, clip.sample(15, new RigPose()).x(Bone.HEAD), CLOSE);
        assertEquals(clip.sample(5, new RigPose()).x(Bone.HEAD), clip.sample(45, new RigPose()).x(Bone.HEAD), CLOSE);
        float eased = clip.sample(5, new RigPose()).moveY();
        assertTrue(eased > -2.0F && eased < 0.0F, "ease-in starts slow: " + eased);
        assertEquals(-4.0F, clip.sample(10, new RigPose()).moveY(), CLOSE);
    }

    @Test
    void bundledEmotesLoadAndRegisterAsCommands() throws IOException {
        try (InputStream stream = RigTest.class.getClassLoader().getResourceAsStream("rig/emotes.yml")) {
            assertNotNull(stream);
            ConfigurationSection root = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            EmoteLibrary library = EmoteLibrary.read(List.of(root));
            for (String name : List.of("breathe", "wave", "swing", "nod", "point", "clap", "cheer", "bow",
                    "look-around", "sit", "sitting")) {
                assertNotNull(library.get(name), name);
            }
            assertTrue(library.get("breathe").loop());
            assertFalse(library.get("wave").sample(10, new RigPose()).rest());
            try {
                Emote.register(library.fallbacks());
                Emote clap = Emote.parse("clap");
                assertNotNull(clap);
                assertEquals("clap", clap.key());
                assertTrue(clap.needsArm());
                assertEquals(Emote.WAVE, Emote.parse("wave"));
                assertEquals(Emote.SIT, Emote.parse("SIT"));
                assertTrue(Stream.of(Emote.values()).anyMatch(emote -> emote.key().equals("bow")));
                assertNull(Emote.parse("NONE"));
            } finally {
                Emote.register(Map.of());
            }
            assertNull(Emote.parse("clap"));
        }
    }

    private static RigSettings settings(String key) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("""
                npc:
                  rig:
                    mineskin-key: "%s"
                    min-delay-millis: 1000
                    limited-delay-millis: 30000
                    retry-minutes: 1
                """.formatted(key));
        return RigSettings.read(config, "textures.minecraft.net");
    }

    private static final class FakeHttp implements MineSkinClient.Transport {
        private final List<Reply> replies = new ArrayList<>();
        private final List<Map<String, String>> headers = new ArrayList<>();
        private final List<byte[]> bodies = new ArrayList<>();
        private final AtomicInteger posts = new AtomicInteger();

        @Override
        public Reply post(URI uri, Map<String, String> sent, byte[] body) {
            posts.incrementAndGet();
            headers.add(sent);
            bodies.add(body);
            if (!replies.isEmpty()) return replies.remove(0);
            return ok("value-" + posts.get(), 1000);
        }

        @Override
        public Reply get(URI uri, Map<String, String> sent) {
            return new Reply(404, new byte[0]);
        }

        static Reply ok(String value, long next) {
            return new Reply(200, ("{\"success\":true,\"skin\":{\"texture\":{\"data\":{\"value\":\"" + value
                    + "\",\"signature\":\"sig\"}}},\"rateLimit\":{\"next\":{\"relative\":" + next + "}}}")
                    .getBytes(StandardCharsets.UTF_8));
        }

        static Reply limited(long next) {
            return new Reply(429, ("{\"success\":false,\"errors\":[{\"code\":\"rate_limit\"}],"
                    + "\"rateLimit\":{\"next\":{\"relative\":" + next + "}}}").getBytes(StandardCharsets.UTF_8));
        }
    }

    @Test
    void mineSkinUploadSendsAMultipartFileWithTheKey() throws InvalidConfigurationException {
        RigSettings settings = settings("secret-key");
        FakeHttp http = new FakeHttp();
        http.replies.add(FakeHttp.ok("abc", 1500));
        MineSkinClient client = new MineSkinClient(http, () -> settings);
        byte[] png = SkinCutter.png(SkinCutter.part(skin(64), Piece.BODY_UPPER, false));

        MineSkinClient.Result result = client.upload(png, "classic");
        assertTrue(result.ok());
        assertEquals(new Texture("abc", "sig"), result.texture());
        assertEquals(1500L, result.waitMillis());
        assertEquals("Bearer secret-key", http.headers.get(0).get("Authorization"));
        assertTrue(http.headers.get(0).get("Content-Type").startsWith("multipart/form-data; boundary="));
        String body = new String(http.bodies.get(0), StandardCharsets.ISO_8859_1);
        assertTrue(body.contains("name=\"file\"; filename=\"skin.png\""));
        assertTrue(body.contains("name=\"variant\"\r\n\r\nclassic"));
        assertTrue(body.contains("name=\"visibility\"\r\n\r\nunlisted"));

        http.replies.add(FakeHttp.limited(4000));
        MineSkinClient.Result limited = client.upload(png, "classic");
        assertFalse(limited.ok());
        assertTrue(limited.limited());
        assertEquals(4000L, limited.waitMillis());

        http.replies.add(new MineSkinClient.Transport.Reply(429, new byte[0]));
        assertEquals(30000L, client.upload(png, "classic").waitMillis());

        http.replies.add(new MineSkinClient.Transport.Reply(400,
                "{\"errors\":[{\"code\":\"invalid_image\"}]}".getBytes(StandardCharsets.UTF_8)));
        MineSkinClient.Result failed = client.upload(png, "classic");
        assertFalse(failed.ok() || failed.limited());
        assertEquals("invalid_image", failed.error());

        FakeHttp none = new FakeHttp();
        RigSettings keyless = settings("");
        assertFalse(new MineSkinClient(none, () -> keyless).upload(png, "classic").ok());
        assertEquals(0, none.posts.get());
    }

    @Test
    void rigSkinsUploadEachPartOnceWaitOnRateLimitsAndReuseTheCache(@TempDir Path folder)
            throws InvalidConfigurationException, IOException {
        RigSettings settings = settings("secret-key");
        FakeHttp http = new FakeHttp();
        http.replies.add(FakeHttp.limited(5000));
        AtomicLong clock = new AtomicLong(1_000_000L);
        List<String> warnings = new ArrayList<>();
        RigSkins skins = new RigSkins(folder, () -> settings, new MineSkinClient(http, () -> settings), clock::get,
                (key, name) -> warnings.add(key), null);
        Texture source = new Texture("source-value", "source-signature");
        BufferedImage image = skin(64);

        assertNull(skins.prepare(source, image, false));
        assertEquals(10, skins.queued());
        assertEquals(5000L, skins.pump());
        assertEquals(10, skins.queued());
        assertEquals(1, http.posts.get());
        clock.addAndGet(1000L);
        assertEquals(4000L, skins.pump(), "no request before the rate limit allows it");
        assertEquals(1, http.posts.get());

        clock.addAndGet(4000L);
        int guard = 0;
        while (skins.queued() > 0 && guard++ < 100) {
            long wait = skins.pump();
            if (wait > 0L) clock.addAndGet(wait);
        }
        assertEquals(0, skins.queued());
        assertEquals(11, http.posts.get());
        assertTrue(warnings.isEmpty());

        RigSkins.Parts parts = skins.prepare(source, image, false);
        assertNotNull(parts);
        assertEquals(11, parts.textures().size());
        assertEquals(source, parts.textures().get(Piece.HEAD));
        assertFalse(parts.slim());
        try (Stream<Path> files = Files.list(folder)) {
            assertEquals(10L, files.filter(file -> file.toString().endsWith(".yml")).count());
        }

        FakeHttp silent = new FakeHttp();
        RigSkins again = new RigSkins(folder, () -> settings, new MineSkinClient(silent, () -> settings), clock::get,
                (key, name) -> warnings.add(key), null);
        RigSkins.Parts cached = again.prepare(source, image, false);
        assertNotNull(cached);
        assertEquals(parts.textures(), cached.textures());
        assertEquals(0, again.queued());
        assertEquals(0, silent.posts.get());
    }

    @Test
    void failedUploadsAreRetriedUntilTheyWork(@TempDir Path folder) throws InvalidConfigurationException {
        RigSettings settings = settings("secret-key");
        FakeHttp http = new FakeHttp();
        for (int i = 0; i < 3; i++) {
            http.replies.add(new MineSkinClient.Transport.Reply(502,
                    "{\"errors\":[{\"code\":\"bad_gateway\"}]}".getBytes(StandardCharsets.UTF_8)));
        }
        AtomicLong clock = new AtomicLong(1_000_000L);
        List<String> warnings = new ArrayList<>();
        RigSkins skins = new RigSkins(folder, () -> settings, new MineSkinClient(http, () -> settings), clock::get,
                (key, name) -> warnings.add(key), null);
        Texture source = new Texture("retry-value", "retry-signature");
        assertNull(skins.prepare(source, skin(64), false));
        int guard = 0;
        while (skins.queued() > 0 && guard++ < 100) {
            long wait = skins.pump();
            if (wait > 0L) clock.addAndGet(wait);
        }
        assertEquals(0, skins.queued());
        assertEquals(13, http.posts.get());
        assertNotNull(skins.prepare(source, skin(64), false));
        assertFalse(warnings.isEmpty());
    }

    @Test
    void withoutAKeyTheRigWarnsOnceAndStaysAPlayerNpc(@TempDir Path folder) throws InvalidConfigurationException {
        RigSettings settings = settings("");
        FakeHttp http = new FakeHttp();
        List<String> warnings = new ArrayList<>();
        RigSkins skins = new RigSkins(folder, () -> settings, new MineSkinClient(http, () -> settings),
                System::currentTimeMillis, (key, name) -> warnings.add(key), null);
        Texture source = new Texture("v", "s");
        assertNull(skins.prepare(source, skin(64), false));
        assertNull(skins.prepare(source, skin(64), false));
        assertEquals(List.of("npc.rig-no-key"), warnings);
        assertEquals(0, skins.queued());
        assertEquals(0, http.posts.get());
        assertFalse(settings.uploads());
    }

    @Test
    void cachedPartsBuildTheRigWithoutAKey(@TempDir Path folder) throws InvalidConfigurationException {
        RigSettings keyed = settings("key");
        FakeHttp http = new FakeHttp();
        AtomicLong clock = new AtomicLong();
        RigSkins first = new RigSkins(folder, () -> keyed, new MineSkinClient(http, () -> keyed), clock::get,
                (key, name) -> { }, null);
        Texture source = new Texture("cached-value", "cached-signature");
        first.prepare(source, skin(64), false);
        int guard = 0;
        while (first.queued() > 0 && guard++ < 100) {
            long wait = first.pump();
            if (wait > 0L) clock.addAndGet(wait);
        }
        RigSettings none = settings("");
        List<String> warnings = new ArrayList<>();
        RigSkins second = new RigSkins(folder, () -> none, new MineSkinClient(http, () -> none), clock::get,
                (key, name) -> warnings.add(key), null);
        assertNotNull(second.prepare(source, skin(64), false));
        assertTrue(warnings.isEmpty());
    }
}
