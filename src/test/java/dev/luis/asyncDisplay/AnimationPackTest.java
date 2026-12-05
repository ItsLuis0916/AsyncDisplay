package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.animation.TextEffect;
import dev.luis.asyncDisplay.life.Overlay;
import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.IdlePool;
import dev.luis.asyncDisplay.rig.Bone;
import dev.luis.asyncDisplay.rig.Clip;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import dev.luis.asyncDisplay.rig.Gear;
import dev.luis.asyncDisplay.rig.Piece;
import dev.luis.asyncDisplay.rig.RigMath;
import dev.luis.asyncDisplay.rig.RigPose;
import dev.luis.asyncDisplay.rig.RigSettings;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimationPackTest {

    private static final RigMath.Head HEAD = new RigMath.Head(0.5F, -0.25F, 180.0F);
    private static final float CLOSE = 1.0E-4F;
    private static final List<String> OLD = List.of("breathe", "wave", "swing", "nod", "point", "clap", "cheer", "bow",
            "look-around", "sit", "sitting");
    private static final List<String> NEW = List.of("dance", "jump", "cheer-jump", "laugh", "think", "facepalm",
            "shrug", "salute", "kneel", "wave-both", "point-at", "flex", "stretch", "yawn", "arms-crossed", "lean",
            "sweep", "sit-down", "seated", "stand-up", "celebrate", "bow-deep", "glance", "shake", "sneak", "hammer",
            "gavel", "present", "weigh", "scout");

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                AnimationPackTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    private static String plain(String mini) {
        return PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(mini));
    }

    private static Vector3f center(RigMath.Placement placement) {
        return new Vector3f(placement.translation());
    }

    @Test
    void elbowsAndKneesHangOffTheirLimbs() {
        assertEquals(Bone.RIGHT_ARM, Bone.RIGHT_FOREARM.parent());
        assertEquals(Bone.LEFT_ARM, Bone.LEFT_FOREARM.parent());
        assertEquals(Bone.RIGHT_LEG, Bone.RIGHT_SHIN.parent());
        assertEquals(Bone.LEFT_LEG, Bone.LEFT_SHIN.parent());
        for (Bone bone : Bone.values()) {
            if (bone.parent() != null) assertTrue(bone.parent().ordinal() < bone.ordinal(), bone.name());
        }
        assertEquals(Bone.RIGHT_FOREARM, Piece.RIGHT_ARM_LOWER.bone());
        assertEquals(Bone.RIGHT_ARM, Piece.RIGHT_ARM_UPPER.bone());
        assertEquals(Bone.LEFT_SHIN, Piece.LEFT_LEG_LOWER.bone());
        assertEquals(Bone.RIGHT_FOREARM, Gear.MAIN_HAND.bone());
        assertTrue(Gear.OFF_HAND.hand());

        Matrix4f[] rest = RigMath.bones(new RigPose(), 0.0F);
        Matrix4f[] bent = RigMath.bones(new RigPose().rotate(Bone.RIGHT_FOREARM, -90.0F, 0.0F, 0.0F), 0.0F);
        RigMath.Placement upper = RigMath.place(Piece.RIGHT_ARM_UPPER, false, rest, 1.0F, HEAD);
        assertEquals(0.0F, center(upper).distance(center(RigMath.place(Piece.RIGHT_ARM_UPPER, false, bent, 1.0F,
                HEAD))), CLOSE);
        Vector3f lower = Piece.RIGHT_ARM_LOWER.center(false).div(16.0F);
        Vector3f hand = bent[Bone.RIGHT_FOREARM.ordinal()].transformPosition(new Vector3f(lower));
        Vector3f hanging = rest[Bone.RIGHT_FOREARM.ordinal()].transformPosition(new Vector3f(lower));
        assertFalse(RigMath.place(Piece.RIGHT_ARM_LOWER, false, bent, 1.0F, HEAD)
                .near(RigMath.place(Piece.RIGHT_ARM_LOWER, false, rest, 1.0F, HEAD), CLOSE));
        assertTrue(hand.z > hanging.z + 0.15F, hand + " " + hanging);
        assertEquals(18.0F / 16.0F, hand.y, 0.05F);

        Matrix4f[] knee = RigMath.bones(new RigPose().rotate(Bone.LEFT_SHIN, 90.0F, 0.0F, 0.0F), 0.0F);
        Vector3f foot = knee[Bone.LEFT_SHIN.ordinal()].transformPosition(Piece.LEFT_LEG_LOWER.center(false).div(16.0F));
        assertTrue(foot.z < -0.15F, foot.toString());
        assertEquals(6.0F / 16.0F, foot.y, 0.05F);
    }

    @Test
    void oldClipsLookTheSameWithTheNewBones() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        for (String name : OLD) {
            Clip clip = library.get(name);
            assertNotNull(clip, name);
            for (int tick = 0; tick <= clip.length(); tick += 3) {
                RigPose pose = clip.sample(tick, new RigPose());
                for (Bone bone : List.of(Bone.RIGHT_FOREARM, Bone.LEFT_FOREARM, Bone.RIGHT_SHIN, Bone.LEFT_SHIN)) {
                    assertEquals(0.0F, pose.x(bone), name);
                    assertEquals(0.0F, pose.y(bone), name);
                    assertEquals(0.0F, pose.z(bone), name);
                }
                Matrix4f[] bones = RigMath.bones(pose, 30.0F);
                for (Piece piece : List.of(Piece.RIGHT_ARM_LOWER, Piece.LEFT_ARM_LOWER, Piece.RIGHT_LEG_LOWER,
                        Piece.LEFT_LEG_LOWER)) {
                    Matrix4f[] old = bones.clone();
                    old[piece.bone().ordinal()] = bones[piece.bone().parent().ordinal()];
                    RigMath.Placement now = RigMath.place(piece, false, bones, 1.0F, HEAD);
                    RigMath.Placement before = RigMath.place(piece, false, old, 1.0F, HEAD);
                    assertTrue(now.near(before, CLOSE), name + " " + piece + " at " + tick);
                }
            }
        }
    }

    @Test
    void everyNewEmoteIsShippedAndEndsAtRest() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        assertTrue(NEW.size() >= 15);
        Set<String> moved = new HashSet<>();
        for (String name : NEW) {
            Clip clip = library.get(name);
            assertNotNull(clip, name);
            RigPose middle = clip.sample(clip.length() / 2.0D, new RigPose());
            assertFalse(middle.rest() && !name.equals("glance"), name + " does nothing");
            if (!clip.loop()) assertTrue(clip.sample(clip.length() - 0.001D, new RigPose()).rest()
                    || near(clip.sample(clip.length() - 0.001D, new RigPose()), new RigPose(), 0.5F), name);
            for (Bone bone : List.of(Bone.RIGHT_FOREARM, Bone.LEFT_FOREARM, Bone.RIGHT_SHIN, Bone.LEFT_SHIN)) {
                if (middle.x(bone) != 0.0F || middle.z(bone) != 0.0F) moved.add(name);
            }
        }
        assertTrue(moved.size() >= 10, moved.toString());
        assertEquals(Clip.Face.BODY, library.get("point-at").face());
        assertEquals(Clip.Face.HEAD, library.get("glance").face());
        assertEquals(Clip.Face.NONE, library.get("wave").face());
        assertTrue(library.get("arms-crossed").loop());
    }

    private static boolean near(RigPose a, RigPose b, float epsilon) {
        for (Bone bone : Bone.values()) {
            if (Math.abs(a.x(bone) - b.x(bone)) > epsilon || Math.abs(a.y(bone) - b.y(bone)) > epsilon
                    || Math.abs(a.z(bone) - b.z(bone)) > epsilon) return false;
        }
        return Math.abs(a.moveY() - b.moveY()) <= epsilon;
    }

    @Test
    void blendingMovesFromTheOldPoseToTheNewOne() {
        RigPose from = new RigPose().rotate(Bone.RIGHT_ARM, -100.0F, 0.0F, 0.0F).move(0.0F, -6.0F, 0.0F);
        RigPose to = new RigPose().rotate(Bone.LEFT_ARM, 40.0F, 0.0F, 0.0F);
        RigPose half = to.copy().blend(from, 0.5F);
        assertEquals(-50.0F, half.x(Bone.RIGHT_ARM), CLOSE);
        assertEquals(20.0F, half.x(Bone.LEFT_ARM), CLOSE);
        assertEquals(-3.0F, half.moveY(), CLOSE);
        assertEquals(-100.0F, to.copy().blend(from, 0.0F).x(Bone.RIGHT_ARM), CLOSE);
        assertEquals(40.0F, to.copy().blend(from, 1.0F).x(Bone.LEFT_ARM), CLOSE);
        assertEquals(40.0F, to.copy().blend(null, 0.3F).x(Bone.LEFT_ARM), CLOSE);
    }

    @Test
    void idlePoolPicksByWeightWithinTheGap() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        try {
            Emote.register(library.fallbacks(), library.loops());
            YamlConfiguration object = new YamlConfiguration();
            object.loadFromString("""
                    emote:
                      idle-pool:
                        gap-seconds: [4, 10]
                        emotes:
                          - { emote: arms-crossed, weight: 3 }
                          - "look-around:1"
                          - { emote: nonsense, weight: 5 }
                          - { emote: stretch, weight: 0 }
                    """);
            IdlePool pool = IdlePool.read(object);
            assertNotNull(pool);
            assertEquals(2, pool.entries().size());
            assertEquals(4000L, pool.gap(0.0D));
            assertEquals(10000L, pool.gap(1.0D));
            assertEquals(7000L, pool.gap(0.5D));
            assertEquals("arms-crossed", pool.pick(0.0D).key());
            assertEquals("arms-crossed", pool.pick(0.74D).key());
            assertEquals("look-around", pool.pick(0.76D).key());
            assertEquals("look-around", pool.pick(1.0D).key());
            assertNull(IdlePool.read(new YamlConfiguration()));
        } finally {
            Emote.register(java.util.Map.of());
        }
    }

    @Test
    void chainsParseInOrderAndRejectUnknownSteps() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        try {
            Emote.register(library.fallbacks(), library.loops());
            assertEquals(List.of("wave", "bow"), Emote.chain("wave>bow").stream().map(Emote::key).toList());
            assertEquals(List.of("wave", "bow", "nod"), Emote.chain("[wave, bow, nod]").stream().map(Emote::key)
                    .toList());
            assertEquals(List.of("dance"), Emote.chain("dance").stream().map(Emote::key).toList());
            assertTrue(Emote.chain("wave>nope").isEmpty());
            assertTrue(Emote.chain(null).isEmpty());
        } finally {
            Emote.register(java.util.Map.of());
        }
    }

    @Test
    void entitiesWithoutRigNodSneakAndShake() {
        Emote.Timing timing = new Emote.Timing(24, 8, 20.0F);
        float deepest = 0.0F;
        for (long tick = 0; tick < 24; tick++) {
            deepest = Math.max(deepest, Emote.NOD.frame(timing, tick - 1, tick).pitchOffset());
        }
        assertTrue(deepest > 10.0F && deepest <= 20.0F, deepest + "");
        assertTrue(Emote.SNEAK.frame(timing, -1L, 0L).sneak());
        assertFalse(Emote.SNEAK.frame(timing, 7L, 8L).sneak());
        assertNotEquals(0.0F, Emote.SHAKE.frame(timing, 1L, 2L).yawOffset());
        assertTrue(Emote.NOD.frame(timing, 23L, 24L).done());
        assertFalse(Emote.NOD.needsArm());
    }

    @Test
    void typewriterRevealsOneLetterPerStepAndKeepsTheTags() {
        TextEffect effect = TextEffect.split("<fx:typewriter:40><#FF0000>Hi <b>you", null).effect();
        String body = TextEffect.split("<fx:typewriter:40><#FF0000>Hi <b>you", null).body();
        assertEquals(TextEffect.Type.TYPEWRITER, effect.type());
        assertEquals(40L, effect.stepMillis());
        assertEquals("", plain(effect.apply(body, 0L)).replace(effect.cursor(), ""));
        assertEquals("Hi", plain(effect.apply(body, 80L)).replace(effect.cursor(), ""));
        assertEquals("Hi y", plain(effect.apply(body, 160L)).replace(effect.cursor(), ""));
        assertEquals("Hi you", plain(effect.apply(body, 400L)));
        assertTrue(effect.apply(body, 80L).startsWith("<#FF0000>"));
        assertFalse(effect.settled(body, 200L));
        assertTrue(effect.settled(body, 240L));
    }

    @Test
    void scrambleKeepsTheLengthAndDecodesFromTheLeft() {
        TextEffect.Line line = TextEffect.split("<fx:scramble:50>SECRET CODE", null);
        String body = line.body();
        String early = plain(line.effect().apply(body, 0L));
        String half = plain(line.effect().apply(body, 300L));
        assertEquals(body.length(), early.length());
        assertEquals(' ', early.charAt(6));
        assertTrue(half.startsWith("SECRET"), half);
        assertEquals(body, plain(line.effect().apply(body, 5000L)));
    }

    @Test
    void marqueeShowsAFixedWidthWindowThatWraps() {
        TextEffect.Line line = TextEffect.split("<fx:marquee:8><#00B0FF>ABCDEFGHIJKL", null);
        TextEffect effect = line.effect();
        assertEquals(8, effect.width());
        assertEquals("ABCDEFGH", plain(effect.apply(line.body(), 0L)));
        assertEquals("BCDEFGHI", plain(effect.apply(line.body(), effect.stepMillis())));
        String wrapped = plain(effect.apply(line.body(), effect.stepMillis() * 10L));
        assertEquals(8, wrapped.length());
        assertTrue(wrapped.startsWith("KL"), wrapped);
        assertTrue(effect.apply(line.body(), effect.stepMillis() * 3L).contains("#00B0FF"));
        TextEffect.Line shortLine = TextEffect.split("<fx:marquee:20>short", null);
        assertEquals("short", shortLine.effect().apply(shortLine.body(), 999L));
        assertFalse(effect.settled(line.body(), 1_000_000L));
    }

    @Test
    void counterCountsUpToTheShownValueAndKeepsSeparators() {
        TextEffect.Line line = TextEffect.split("<fx:counter:1000><white>#1 <gold>12,500 <gray>coins", null);
        TextEffect effect = line.effect();
        String start = plain(effect.apply(line.body(), 0L));
        String middle = plain(effect.apply(line.body(), 500L));
        String end = plain(effect.apply(line.body(), 1000L));
        assertEquals("#0 0 coins", start);
        assertEquals("#1 12,500 coins", end);
        int value = Integer.parseInt(middle.split(" ")[1].replace(",", ""));
        assertTrue(value > 6000 && value < 12500, middle);
        assertTrue(effect.settled(line.body(), 1000L));
        assertEquals("3.50", plain(TextEffect.split("<fx:counter:100>3.50", null).effect()
                .apply("3.50", 100L)));
    }

    @Test
    void colourEffectsOnlyChangeColours() {
        for (String type : List.of("wave", "rainbow", "gradient", "blink")) {
            TextEffect.Line line = TextEffect.split("<fx:" + type + ">Leaderboard", null);
            assertNotNull(line.effect(), type);
            for (long at = 0L; at < 3000L; at += 250L) {
                assertEquals("Leaderboard", plain(line.effect().apply(line.body(), at)), type + " at " + at);
            }
        }
        for (String type : List.of("rainbow", "gradient")) {
            TextEffect.Line line = TextEffect.split("<fx:" + type + "><#FFDF25><b>TOP", null);
            String early = line.effect().apply(line.body(), 0L);
            String later = line.effect().apply(line.body(), 1000L);
            assertNotEquals(early, later, type);
            int tags = early.split("<#[0-9A-F]{6}>").length - 1 - 1;
            assertTrue(tags >= 2 && tags <= 3, type + " " + early);
        }
        TextEffect.Line wave = TextEffect.split("<fx:wave>Leaderboard", null);
        assertNotEquals(wave.effect().apply(wave.body(), 0L), wave.effect().apply(wave.body(), 300L));
        assertNull(TextEffect.split("plain line", null).effect());
        assertEquals("plain line", TextEffect.split("plain line", null).body());
    }

    @Test
    void tiltRollsRowsAroundTheBoardAndStaysAUnitRotation() {
        Overlay tilted = new Overlay(1.0F, 0.0F, 30.0F, null, null, 2, 10.0F);
        float[] q = tilted.rotation();
        assertEquals(1.0F, q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3], CLOSE);
        float[] up = new Overlay(1.0F, 0.0F, 0.0F, null, null, 2, 90.0F).place(0.0F, 1.0F, 0.0F);
        assertEquals(-1.0F, up[0], CLOSE);
        assertEquals(0.0F, up[1], CLOSE);
        assertTrue(tilted.transforms());
        assertTrue(new Overlay(1.0F, 0.0F, 0.0F, null, null, 0, 5.0F).moves(Overlay.NONE));
    }

    @Test
    void newSettingsHaveDefaults() throws Exception {
        RigSettings rig = RigSettings.read(new YamlConfiguration(), "");
        assertEquals(6, rig.blendTicks());
        assertEquals(2, rig.leadTicks());
        assertEquals(0.0F, rig.kneeAngle());
        RigSettings shipped = RigSettings.read(load("config.yml"), "");
        assertEquals(20.0F, shipped.kneeAngle());
    }
}
