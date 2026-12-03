package dev.luis.asyncDisplay;

import com.sun.net.httpserver.HttpServer;
import dev.luis.asyncDisplay.animation.AnimationSettings;
import dev.luis.asyncDisplay.animation.AnimationState;
import dev.luis.asyncDisplay.animation.BarMode;
import dev.luis.asyncDisplay.animation.BoardRenderer;
import dev.luis.asyncDisplay.animation.Frame;
import dev.luis.asyncDisplay.animation.TransitionType;
import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.model.ModelData;
import dev.luis.asyncDisplay.model.ModelPart;
import dev.luis.asyncDisplay.model.ModelReader;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.render.PacketBoard;
import dev.luis.asyncDisplay.render.PacketDisplay;
import dev.luis.asyncDisplay.rig.Gear;
import dev.luis.asyncDisplay.rig.RigMath;
import dev.luis.asyncDisplay.rig.RigPose;
import dev.luis.asyncDisplay.rig.RigSettings;
import dev.luis.asyncDisplay.rig.Bone;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpawnFindingsTest {

    private static final String BDENGINE = """
            {"content":{"passengers":[
            "{id:\\"minecraft:item_display\\",item:{id:\\"minecraft:player_head\\",components:{\\"minecraft:profile\\":{properties:[{name:\\"textures\\",value:\\"ewogIH0=\\"}],id:[I;-1449908646,210732632,-1721992006,1011330232]}}},transformation:[0.7f,0f,0f,-0.06290625f,0f,0.3406266532f,-0.0804579587f,1.2827145107f,0f,0.0804579587f,0.3406266532f,0.2878535329f,0f,0f,0f,1f],Tags:[\\"bde_vergil_0\\"]},{id:\\"minecraft:block_display\\",block_state:{id:\\"minecraft:smooth_quartz\\"},transformation:[0.0625f,0.0293418474f,0f,-0.5f,0f,0.8191074275f,-0.0025278791f,0f,0f,0.0905750084f,0.0228606611f,0f,0f,0f,0f,1f],Tags:[\\"bde_vergil_27\\"]}"
            ]}}
            """;

    @Test
    void currentBdengineBlockStatesAreRead() {
        ModelData data = ModelReader.read(BDENGINE, "ad", 2, 100);
        assertEquals(2, data.parts().size());
        assertEquals(0, data.skipped());
        assertTrue(data.parts().stream().anyMatch(part -> part.kind() == ModelPart.Kind.BLOCK
                && part.content().equals("minecraft:smooth_quartz")));
        assertTrue(data.parts().stream().anyMatch(part -> part.content()
                .startsWith("minecraft:player_head[minecraft:profile=")));
    }

    @Test
    void propertiesAreReadAndUnreadablePartsAreCounted() {
        ModelData data = ModelReader.read("""
                {"passengers":["{id:'block_display',block_state:{id:'minecraft:oak_slab',properties:{type:'top'}}}",
                "{id:'block_display',block_state:{kind:'minecraft:stone'}},{id:'item_display',item:{count:1}}",
                "{id:'interaction'},{id:'block_display',block_state:{id:'minecraft:air'}}",
                "{id:'block_display',Passengers:[{id:'text_display',text:'a'}]}"]}
                """, "ad", 2, 100);
        assertEquals(2, data.parts().size());
        assertEquals(3, data.skipped());
        assertTrue(data.parts().stream().anyMatch(part -> part.content().equals("minecraft:oak_slab[type=top]")));
    }

    @Test
    void barFillStaysOnTheTrackAndStartsAfterTheResetSettled() throws Exception {
        AnimationSettings settings = new AnimationSettings("bar");
        settings.setTransition(TransitionType.SLIDE);
        settings.setTransitionMillis(450L);
        settings.bar().setMode(BarMode.BAR);
        for (int i = 0; i < 2; i++) {
            settings.frames().add(new Frame(List.of("a", "b", "c"), 1000L));
        }
        PacketBoard board = new PacketBoard(null, "bar", new Location(null, 0.0D, 0.0D, 0.0D), false, 0.25D);
        BoardRenderer renderer = new BoardRenderer(() -> 1000L);
        AnimationState state = new AnimationState(settings, 0L);
        AnimationState.Phase before = state.phase();
        float enteringY = Float.NaN;
        long holdingSince = -1L;
        long filling = -1L;
        for (long now = 0L; now <= 2400L; now += 50L) {
            state.advance(now);
            renderer.render(board, settings, state, now);
            PacketDisplay track = row(board, 3);
            PacketDisplay fill = row(board, 4);
            assertEquals(track.translation().getY(), fill.translation().getY(), 1.0E-6F);
            if (state.phase() == AnimationState.Phase.ENTERING) enteringY = track.translation().getY();
            if (before == AnimationState.Phase.ENTERING && state.phase() == AnimationState.Phase.HOLDING) {
                holdingSince = now;
                assertEquals(track.translation().getY(), enteringY, 0.05F);
            }
            if (holdingSince >= 0L && filling < 0L && fill.scale().getX() > 0.5F) filling = now;
            before = state.phase();
        }
        assertTrue(holdingSince >= 0L);
        assertTrue(filling - holdingSince >= 100L);
    }

    private static PacketDisplay row(PacketBoard board, int index) throws ReflectiveOperationException {
        Field field = PacketBoard.class.getDeclaredField("rows");
        field.setAccessible(true);
        return (PacketDisplay) ((List<?>) field.get(board)).get(index);
    }

    @Test
    void rigGearFollowsItsBone() {
        RigSettings settings = RigSettings.read(new YamlConfiguration(), "textures.minecraft.net");
        RigMath.Placement[] rest = RigMath.placements(new RigPose(), 0.0F, false, 1.0F, settings);
        RigMath.Placement[] raised = RigMath.placements(
                new RigPose().rotate(Bone.RIGHT_ARM, -90.0F, 0.0F, 0.0F), 0.0F, false, 1.0F, settings);
        int hand = RigMath.slot(Gear.MAIN_HAND);
        Vector3f low = rest[hand].translation();
        Vector3f high = raised[hand].translation();
        assertTrue(high.y > low.y && high.z > low.z);
        int helmet = RigMath.slot(Gear.HELMET);
        assertTrue(rest[helmet].near(raised[helmet], 1.0E-5F));
        assertEquals(Gear.HEADWEAR, Gear.of("helmet", true));
        assertNull(Gear.of("boots", false));
    }

    @Test
    void limitedProfileLookupFallsBackAndUnknownNamesAreNamed(@TempDir Path folder) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        answer(server, "/limited/", 429, "");
        answer(server, "/fallback/Grumm", 200, "{\"id\":\"1\"}");
        answer(server, "/fallback/Nobody", 404, "");
        answer(server, "/session/", 200, "{\"properties\":[{\"name\":\"textures\",\"value\":\"v\"}]}");
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        YamlConfiguration config = new YamlConfiguration();
        config.set("npc.skin.profile-url", url + "/limited/");
        config.set("npc.skin.profile-fallback-url", url + "/fallback/");
        config.set("npc.skin.session-url", url + "/session/");
        CompletableFuture<String> failure = new CompletableFuture<>();
        try (SkinService service = new SkinService(folder, () -> new Settings(config),
                (key, name) -> failure.complete(key + " " + name))) {
            SkinSource grumm = SkinSource.parse("Grumm");
            for (int i = 0; i < 100 && service.get(grumm) == null; i++) Thread.sleep(50L);
            assertEquals("v", service.get(grumm).value());
            service.get(SkinSource.parse("Nobody"));
            assertEquals("npc.skin-unknown Nobody", failure.get(5L, TimeUnit.SECONDS));
        } finally {
            server.stop(0);
        }
    }

    private static void answer(HttpServer server, String path, int status, String body) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1L : bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            } catch (IOException ignored) {
                exchange.close();
            }
        });
    }
}
