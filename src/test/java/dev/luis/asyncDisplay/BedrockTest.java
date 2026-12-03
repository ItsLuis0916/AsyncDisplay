package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.model.BedrockView;
import dev.luis.asyncDisplay.model.ModelPart;
import dev.luis.asyncDisplay.npc.LegacySkin;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.BoundingBox;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.InputStreamReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockTest {

    private static final BedrockView.Rules RULES = new BedrockView.Rules(0.4D, 1.6D, 0.5D, List.of("air", "head"));

    private static ModelPart part(ModelPart.Kind kind, String content, Matrix4f matrix) {
        return new ModelPart(kind, matrix, Set.of(), content, "NONE", null, 0, (byte) 0, 0, (byte) -1, "FIXED",
                -1, false, -1);
    }

    private static List<BedrockView.Standin> select(float yaw, ModelPart... parts) {
        return BedrockView.select(List.of(parts), yaw, 0.0F, 1.0F, RULES, key -> !key.equals("stick"));
    }

    @Test
    void headOnlyModelFallsBackToText() {
        List<ModelPart> heads = Collections.nCopies(27, part(ModelPart.Kind.ITEM,
                "minecraft:player_head[minecraft:profile={properties:[]}]", new Matrix4f()));
        assertTrue(BedrockView.select(heads, 0.0F, 0.0F, 1.0F, RULES, key -> true).isEmpty());
        assertTrue(select(0.0F).isEmpty());
        assertTrue(select(0.0F, part(ModelPart.Kind.ITEM, "minecraft:stick", new Matrix4f())).isEmpty());
        assertTrue(select(0.0F, part(ModelPart.Kind.BLOCK, "minecraft:stone", new Matrix4f().scale(0.1F))).isEmpty());
    }

    @Test
    void blockSizedPartsBecomeFallingBlocksAtTheirCentre() {
        List<BedrockView.Standin> view = select(0.0F,
                part(ModelPart.Kind.BLOCK, "minecraft:oak_stairs[facing=east]", new Matrix4f().translate(1, 2, 3)),
                part(ModelPart.Kind.ITEM, "minecraft:stone", new Matrix4f().translate(0, 1, 0)),
                part(ModelPart.Kind.ITEM, "minecraft:player_head", new Matrix4f().scale(0.5F)));
        assertEquals(2, view.size());
        assertTrue(view.getFirst().block());
        assertEquals(1.5F, view.get(0).offset().x, 1.0E-5F);
        assertEquals(2.0F, view.get(0).offset().y, 1.0E-5F);
        assertEquals(3.5F, view.get(0).offset().z, 1.0E-5F);
        assertEquals(0.5F, view.get(1).offset().y, 1.0E-5F);

        BedrockView.Standin turned = select(90.0F,
                part(ModelPart.Kind.ITEM, "minecraft:stone", new Matrix4f().translate(0, 0, 2))).getFirst();
        assertEquals(-2.0F, turned.offset().x, 1.0E-5F);
        assertEquals(0.0F, turned.offset().z, 1.0E-5F);
    }

    @Test
    void textPartsStayAndUnseenKeysMatchWholeWords() {
        assertFalse(select(0.0F, part(ModelPart.Kind.TEXT, "", new Matrix4f())).getFirst().block());
        assertTrue(BedrockView.unseen("player_head", List.of("head")));
        assertTrue(BedrockView.unseen("air", List.of("air")));
        assertFalse(BedrockView.unseen("oak_stairs", List.of("air")));
        assertEquals("stone", BedrockView.key("minecraft:stone{a:1}"));
    }

    @Test
    void replacementTextSitsAboveTheModel() {
        Location anchor = BedrockView.textAnchor(null, new BoundingBox(1, 64, 2, 3, 67, 6), 0.35D);
        assertEquals(2.0D, anchor.getX());
        assertEquals(67.35D, anchor.getY(), 1.0E-9D);
        assertEquals(4.0D, anchor.getZ());
        assertEquals(0.84D, BedrockView.textTop(3, 0.28D, 1.5F), 1.0E-9D);
        assertEquals(0.0D, BedrockView.textTop(0, 0.28D, 1.5F));
    }

    @Test
    void shippedConfigKeepsBedrockVisible() {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(getClass().getResourceAsStream("/config.yml")), StandardCharsets.UTF_8));
        assertFalse(config.getStringList("models.bedrock.fallback-text").isEmpty());
        assertTrue(config.getStringList("models.bedrock.unseen-blocks").contains("head"));
    }

    private static BufferedImage skin(int height) {
        BufferedImage image = new BufferedImage(64, height, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < height; y++) image.setRGB(x, y, 0xFF000000);
        }
        return image;
    }

    @Test
    void legacySkinWithSolidHatAreaLosesTheHat() {
        assertTrue(LegacySkin.hidesHat(skin(32)));
        assertFalse(LegacySkin.hidesHat(skin(64)));
        BufferedImage drawn = skin(32);
        drawn.setRGB(40, 8, 0);
        assertFalse(LegacySkin.hidesHat(drawn));
        assertFalse(LegacySkin.hidesHat(null));

        assertEquals((byte) 0x7F, LegacySkin.skinParts(false));
        assertEquals((byte) 0x3F, LegacySkin.skinParts(true));
        int markVariant = ~LegacySkin.skinParts(true) & 0xFF;
        assertEquals(1, markVariant / 64 % 2);
        assertEquals(0, markVariant / 32 % 2);
    }

    @Test
    void skinUrlOnlyFromTheTextureHost() {
        String host = "textures.minecraft.net";
        assertEquals(URI.create("https://textures.minecraft.net/texture/abc"),
                LegacySkin.source(value("http://textures.minecraft.net/texture/abc"), host));
        assertNull(LegacySkin.source(value("http://example.org/texture/abc"), host));
        assertNull(LegacySkin.source("not base64!", host));
        assertNull(LegacySkin.source(Base64.getEncoder().encodeToString("{}".getBytes()), host));
    }

    private static String value(String url) {
        return Base64.getEncoder().encodeToString(
                ("{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}").getBytes(StandardCharsets.UTF_8));
    }
}
