package dev.luis.asyncDisplay;

import dev.luis.asyncDisplay.model.Clip;
import dev.luis.asyncDisplay.model.Lod;
import dev.luis.asyncDisplay.model.Matrices;
import dev.luis.asyncDisplay.model.ModelData;
import dev.luis.asyncDisplay.model.ModelPart;
import dev.luis.asyncDisplay.model.ModelReader;
import dev.luis.asyncDisplay.model.Pose;
import dev.luis.asyncDisplay.model.Snbt;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelTest {

    private static final String EXPORT = """
            {"content":{"version":"1.21.4","type":"full","passengers":[
              "{id:\\"minecraft:block_display\\",block_state:{Name:\\"minecraft:oak_stairs\\",Properties:{facing:\\"north\\",half:\\"bottom\\"}},transformation:[2f,0f,0f,0.5f,0f,2f,0f,1f,0f,0f,2f,-0.5f,0f,0f,0f,1f],Tags:[\\"[BDESERVERTAG]_0\\"],brightness:{sky:15,block:7}},{id:\\"minecraft:item_display\\",item:{id:\\"minecraft:player_head\\",Count:1,components:{\\"minecraft:profile\\":{properties:[{name:\\"textures\\",value:\\"abc=\\"}]}}},item_display:\\"head\\",transformation:[0.25f,0f,0f,0f,0f,0.25f,0f,0f,0f,0f,0.25f,0f,0f,0f,0f,1f],Tags:[\\"[BDESERVERTAG]_1\\",\\"mine\\"]}",
              "{id:\\"minecraft:text_display\\",text:'{\\"text\\":\\"Hallo\\"}',line_width:120,shadow:1b,alignment:\\"left\\",transformation:[1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f],Tags:[\\"[BDESERVERTAG]_2\\"]}"
            ],
            "datapack":{
              "anim_keyframes":{"a1":{
                "0":["data merge entity @e[type=minecraft:block_display,tag=[BDESERVERTAG]_0,limit=1] {transformation:[1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f,0f,0f,0f,0f,1f],interpolation_duration:2,start_interpolation:0}",
                     "camera move 1 2 3","time set day","particle minecraft:flame ~ ~ ~","say hi",
                     "data merge entity @e[tag=[BDESERVERTAG]_0] {Glowing:1b}",
                     "data modify entity @e[tag=[BDESERVERTAG]_0] transformation set value []",
                     "execute as @a run data merge entity @s {interpolation_duration:9}",
                     "data merge entity @e[tag=[BDESERVERTAG]_1,limit=1] {broken"],
                "10":["data merge entity @e[tag=[BDESERVERTAG]_1,limit=1] {interpolation_duration:4}"],
                "2":["playsound minecraft:block.note_block.pling block @a ~ ~ ~ 0.8 1.2"],
                "5":["time set night"],
                "x":["playsound minecraft:ignored block @a"]
              }},
              "sound_keyframes":{"s1":{"0":[],"3":["playsound block.bell.use block @a[distance=..8] ~ ~ ~ 2"]}}
            },
            "meta":{"schema":1,
              "animations":{"a1":{"name":"Turn","durationTicks":40,"stepTicks":3}},
              "sounds":{"s1":{"name":"Chime","durationTicks":8,"stepTicks":4}}}}}
            """;

    @Test
    void billboardPartsDoNotTurnWithTheModel() {
        Matrix4f label = new Matrix4f().translate(0.0F, 2.0F, 0.0F);
        assertArrayEquals(Matrices.toRowMajor(label),
                Matrices.toRowMajor(Matrices.placed("CENTER", 180.0F, 0.0F, 1.0F, label)), 1.0E-6F);
        assertArrayEquals(Matrices.toRowMajor(Matrices.placed(180.0F, 0.0F, 1.0F, label)),
                Matrices.toRowMajor(Matrices.placed("FIXED", 180.0F, 0.0F, 1.0F, label)), 1.0E-6F);
    }

    @Test
    void passengersBecomeParts() {
        ModelData data = ModelReader.read(EXPORT, "spawn", 2, 100);
        assertEquals(3, data.parts().size());

        ModelPart stairs = data.parts().get(0);
        assertEquals(ModelPart.Kind.BLOCK, stairs.kind());
        assertEquals("minecraft:oak_stairs[facing=north,half=bottom]", stairs.content());
        assertEquals(java.util.Set.of("spawn_0"), stairs.tags());
        assertEquals(7 << 4 | 15 << 20, stairs.brightness());
        assertArrayEquals(new float[]{2, 0, 0, 0.5F, 0, 2, 0, 1, 0, 0, 2, -0.5F, 0, 0, 0, 1},
                Matrices.toRowMajor(stairs.matrix()), 1.0E-6F);
        assertEquals(0.5F, stairs.matrix().m30(), 1.0E-6F);

        ModelPart text = data.parts().get(1);
        assertEquals(ModelPart.Kind.TEXT, text.kind());
        assertEquals("Hallo", PlainTextComponentSerializer.plainText().serialize(text.text()));
        assertEquals(120, text.lineWidth());
        assertEquals((byte) 0x09, text.textFlags());

        ModelPart head = data.parts().get(2);
        assertEquals(ModelPart.Kind.ITEM, head.kind());
        assertEquals("minecraft:player_head[minecraft:profile={properties:[{name:\"textures\",value:\"abc=\"}]}]",
                head.content());
        assertEquals("HEAD", head.itemTransform());
        assertEquals(java.util.Set.of("spawn_1", "mine"), head.tags());
        assertEquals(List.of(2), data.tagged("spawn_1"));
        assertTrue(data.volumes()[0] > data.volumes()[2]);
    }

    @Test
    void fileExportHasNoContentWrapper() {
        ModelData data = ModelReader.read("""
                {"passengers":["{id:'minecraft:block_display',block_state:{Name:'minecraft:stone'},Tags:['[BDESERVERTAG]_0']}",
                "{id:'minecraft:block_display',block_state:{Name:'minecraft:air'}}"]}
                """, "ad", 2, 100);
        assertEquals(1, data.parts().size());
        assertEquals(java.util.Set.of("ad_0"), data.parts().get(0).tags());
        assertNull(data.clip(""));
        assertThrows(IllegalArgumentException.class, () -> ModelReader.read("{\"passengers\":[]}", "ad", 2, 100));
        assertThrows(IllegalArgumentException.class, () -> ModelReader.read("nope", "ad", 2, 100));
        assertThrows(IllegalArgumentException.class, () -> ModelReader.read(EXPORT, "ad", 2, 2));
    }

    @Test
    void keyframesKeepOnlyMergeAndPlaysound() {
        ModelData data = ModelReader.read(EXPORT, "spawn", 2, 100);
        Clip clip = data.clip("turn");
        assertNotNull(clip);
        assertEquals("a1", clip.key());
        assertEquals(40, clip.length());
        assertEquals(List.of(0, 6, 30), List.copyOf(clip.steps().keySet()));

        Clip.Step first = clip.steps().get(0);
        assertEquals(1, first.changes().size());
        Clip.Change change = first.changes().get(0);
        assertEquals("spawn_0", change.tag());
        assertEquals(2, change.duration());
        assertEquals(0, change.delay());
        assertNotNull(change.matrix());
        assertTrue(first.sounds().isEmpty());

        Clip.Sound pling = clip.steps().get(6).sounds().get(0);
        assertEquals("minecraft:block.note_block.pling", pling.key());
        assertEquals(0.8F, pling.volume());
        assertEquals(1.2F, pling.pitch());

        Clip.Change slower = clip.steps().get(30).changes().get(0);
        assertNull(slower.matrix());
        assertNull(slower.delay());
        assertEquals(4, slower.duration());

        Clip sound = data.sound("", clip);
        assertEquals(List.of(12), List.copyOf(sound.steps().keySet()));
        assertEquals(13, sound.length());
        assertEquals(2.0F, sound.steps().get(12).sounds().get(0).volume());
        assertEquals(1.0F, sound.steps().get(12).sounds().get(0).pitch());
    }

    @Test
    void missingMetaFallsBackToTheDefaultStep() {
        ModelData data = ModelReader.read("""
                {"passengers":["{id:'block_display',block_state:{Name:'minecraft:stone'},Tags:['t']}"],
                 "datapack":{"anim_keyframes":{"k":{"4":["/data merge entity @e[tag=t] {transformation:{translation:[1f,2f,3f],scale:[2f,2f,2f],left_rotation:[0f,0f,0f,1f],right_rotation:{angle:0f,axis:[0f,1f,0f]}}}"]}}}}
                """, "ad", 5, 10);
        Clip clip = data.clip("");
        assertEquals(List.of(20), List.copyOf(clip.steps().keySet()));
        assertEquals(21, clip.length());
        Matrix4f matrix = clip.steps().get(20).changes().get(0).matrix();
        assertEquals(3.0F, matrix.m32(), 1.0E-6F);
        assertEquals(8.0F, Matrices.volume(matrix), 1.0E-5F);
    }

    @Test
    void lodDropsSmallPartsWithDistance() {
        float[] volumes = {2.0F, 0.5F, 0.02F, 0.001F, 0.0F};
        List<Lod.Level> levels = List.of(new Lod.Level(24, 0.002), new Lod.Level(40, 0.03));
        assertEquals(5, Lod.visible(volumes, 5, 48, levels, 0.0D, 100));
        assertEquals(3, Lod.visible(volumes, 24, 48, levels, 0.0D, 100));
        assertEquals(2, Lod.visible(volumes, 45, 48, levels, 0.0D, 100));
        assertEquals(0, Lod.visible(volumes, 49, 48, levels, 0.0D, 100));
        assertEquals(1, Lod.visible(volumes, 5, 48, levels, 0.0D, 1));
        assertEquals(0, Lod.visible(volumes, 5, 48, levels, 0.0D, 0));
        assertEquals(3, Lod.visible(volumes, 5, 48, levels, 0.01D, 100));
    }

    @Test
    void decompositionRebuildsTheMatrix() {
        Random random = new Random(7L);
        for (int run = 0; run < 2000; run++) {
            float[] values = new float[16];
            values[15] = 1.0F;
            for (int i = 0; i < 12; i++) values[i] = random.nextFloat() * 4.0F - 2.0F;
            if (run % 5 == 0) values[0] = values[4] = values[8] = 0.0F;
            if (run % 11 == 0) values[1] = values[5] = values[9] = 0.0F;
            assertRebuilds(Matrices.fromRowMajor(values));
        }
        assertRebuilds(new Matrix4f().scale(0.0F));
        assertRebuilds(new Matrix4f().scale(1.0F, 1.0F, 0.0F));
        assertRebuilds(new Matrix4f().scale(-1.0F, 1.0F, 1.0F));
        assertRebuilds(Matrices.placed(90.0F, 30.0F, 2.5F, new Matrix4f().translate(1, 2, 3).rotateZ(1.2F)));

        Pose turned = Matrices.decompose(Matrices.placed(40.0F, 0.0F, 2.0F, new Matrix4f()));
        assertEquals(1.0F, Math.abs(turned.right().w), 1.0E-5F);
    }

    private static void assertRebuilds(Matrix4f matrix) {
        Pose pose = Matrices.decompose(matrix);
        assertArrayEquals(Matrices.toRowMajor(matrix), Matrices.toRowMajor(Matrices.compose(pose)), 2.0E-3F);
    }

    @Test
    void snbtSurvivesWriting() {
        String raw = "{a:1b,b:2s,c:3,d:4L,e:1.5f,f:2.5d,g:[I;1,2],h:\"q\\\"uo\\nte\",\"i:j\":[{k:true}],l:word}";
        Object parsed = Snbt.parse(raw);
        assertEquals(parsed, Snbt.parse(Snbt.write(parsed)));
        assertEquals("q\"uo\nte", ((Map<?, ?>) parsed).get("h"));
        assertThrows(IllegalArgumentException.class, () -> Snbt.parse("{a:1"));
        assertThrows(IllegalArgumentException.class, () -> Snbt.parse("[".repeat(200)));
    }
}
