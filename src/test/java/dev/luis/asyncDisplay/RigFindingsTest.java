package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.npc.Emote;
import dev.luis.asyncDisplay.npc.LookTurn;
import dev.luis.asyncDisplay.rig.Bone;
import dev.luis.asyncDisplay.rig.EmoteLibrary;
import dev.luis.asyncDisplay.rig.Piece;
import dev.luis.asyncDisplay.rig.RigMath;
import dev.luis.asyncDisplay.rig.RigPose;
import dev.luis.asyncDisplay.rig.RigSettings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RigFindingsTest {

    private static YamlConfiguration load(String name) throws Exception {
        try (Reader reader = new InputStreamReader(
                Objects.requireNonNull(RigFindingsTest.class.getResourceAsStream("/" + name)),
                StandardCharsets.UTF_8)) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        }
    }

    @Test
    void rigIsAsTallAsAVanillaPlayerAndPivotsShrinkWithIt() throws Exception {
        RigSettings settings = RigSettings.read(load("config.yml"), "textures.minecraft.net");
        assertEquals(0.9375F, settings.scaleBase(), 1.0E-6F);

        RigMath.Placement[] rest = RigMath.placements(new RigPose(), 0.0F, false, 1.0F, settings);
        assertEquals(1.875F, rest[Piece.HEAD.ordinal()].translation().y, 1.0E-4F);
        assertEquals(0.9375F, rest[Piece.HEAD.ordinal()].scale().y, 1.0E-4F);
        assertEquals(-6.0F / 16.0F * 0.9375F, rest[Piece.RIGHT_ARM_UPPER.ordinal()].translation().x, 0.05F);

        RigMath.Placement[] bowed = RigMath.placements(new RigPose().rotate(Bone.BODY, 90.0F, 0.0F, 0.0F), 0.0F,
                false, 2.0F, settings);
        assertEquals(12.0F / 16.0F * 1.875F, bowed[Piece.HEAD.ordinal()].translation().y, 0.2F);

        assertEquals(2.0D, settings.nameTop(0.0F, 1.0D), 1.0E-6D);
        assertEquals(2.0D - 10.0D / 16.0D * 0.9375D, settings.nameTop(-10.0F, 1.0D), 1.0E-6D);
        assertEquals(settings.nameTop(0.0F, 1.0D), settings.nameTop(1.5F, 1.0D), 1.0E-6D);
    }

    @Test
    void sittingFeetPointForwardAndApart() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        for (String name : List.of("sit", "sitting")) {
            Matrix4f[] bones = RigMath.bones(library.get(name).sample(20, new RigPose()), 0.0F);
            Vector3f right = bones[Bone.RIGHT_LEG.ordinal()].transformPosition(new Vector3f(-2.0F / 16, 0, 0));
            Vector3f left = bones[Bone.LEFT_LEG.ordinal()].transformPosition(new Vector3f(2.0F / 16, 0, 0));
            assertTrue(right.z > 10.0F / 16 && left.z > 10.0F / 16, name + " in front " + right + left);
            assertTrue(right.x < -3.0F / 16 && left.x > 3.0F / 16, name + " apart " + right + left);
        }
    }

    @Test
    void headStopsAtTheLimitAndTheBodyFollowsSoftly() {
        assertEquals(0.0F, LookTurn.body(0.0F, 40.0F, true, 60.0F, 10.0F));
        assertEquals(40.0F, LookTurn.head(0.0F, 40.0F, 60.0F));
        assertEquals(60.0F, LookTurn.head(0.0F, 170.0F, 60.0F));
        assertEquals(10.0F, LookTurn.body(0.0F, 170.0F, true, 60.0F, 10.0F));
        float body = 0.0F;
        for (int i = 0; i < 40; i++) {
            float next = LookTurn.body(body, -175.0F, true, 60.0F, 10.0F);
            assertTrue(Math.abs(LookTurn.wrap(next - body)) <= 10.001F);
            body = next;
            assertTrue(Math.abs(LookTurn.wrap(LookTurn.head(body, -175.0F, 60.0F) - body)) <= 60.001F);
        }
        assertEquals(-115.0F, body, 0.001F);
        assertEquals(-105.0F, LookTurn.body(body, 0.0F, false, 60.0F, 10.0F), 0.001F);
        assertEquals(190.0F, LookTurn.head(170.0F, -170.0F, 60.0F), 0.001F);
    }

    @Test
    void loopClipsAreIdleChoicesOnly() throws Exception {
        EmoteLibrary library = EmoteLibrary.read(List.of(load("rig/emotes.yml")));
        try {
            Emote.register(library.fallbacks(), library.loops());
            assertTrue(Emote.parse("breathe").loop() && Emote.parse("sitting").loop());
            assertFalse(Emote.parse("sit").loop() || Emote.WAVE.loop());
            List<Emote> all = List.of(Emote.values());
            assertFalse(Emote.choices(null, all).contains("breathe"));
            assertTrue(Emote.choices("NONE", all).contains("BREATHE"));
        } finally {
            Emote.register(java.util.Map.of());
        }
    }
}
