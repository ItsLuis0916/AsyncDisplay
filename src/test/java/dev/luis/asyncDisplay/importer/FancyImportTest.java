package dev.luis.asyncDisplay.importer;

import dev.luis.asyncDisplay.config.Settings;
import dev.luis.asyncDisplay.editor.ValueCheck;
import dev.luis.asyncDisplay.hologram.HologramSpec;
import dev.luis.asyncDisplay.npc.NpcPose;
import dev.luis.asyncDisplay.npc.NpcSpec;
import dev.luis.asyncDisplay.npc.SkinService;
import dev.luis.asyncDisplay.npc.SkinSource;
import dev.luis.asyncDisplay.npc.Texture;
import dev.luis.asyncDisplay.object.Attach;
import dev.luis.asyncDisplay.object.ObjectType;
import dev.luis.asyncDisplay.object.Position;
import dev.luis.asyncDisplay.store.ObjectStore;
import dev.luis.asyncDisplay.util.TextFormat;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FancyImportTest {

    private static YamlConfiguration resource(String name) throws IOException {
        try (Reader reader = new InputStreamReader(
                FancyImportTest.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        }
    }

    private static Path fixture(String name) throws URISyntaxException {
        return Path.of(FancyImportTest.class.getResource("/fancy/" + name).toURI());
    }

    private static FancyReader.Plan read(Path root, Predicate<String> taken) throws IOException {
        ValueCheck check = new ValueCheck(resource("schema.yml"),
                resource("config.yml").getConfigurationSection("limits"),
                raw -> true, raw -> true, raw -> false, raw -> true, raw -> true, true);
        return FancyReader.read(new FancyReader.Options(root.resolve("FancyNpcs"), root.resolve("FancyHolograms"),
                root.resolve("AsyncHoloAnim"), "-fancy", 5.0D, 2.3D, "c8", false, "https://skin.import/"),
                check, taken);
    }

    private static YamlConfiguration config(FancyReader.Plan plan, String name) {
        return plan.objects().stream().filter(object -> object.name().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError(name)).config();
    }

    private static NpcSpec npc(FancyReader.Plan plan, String name) {
        return NpcSpec.read(config(plan, name), 48.0F, 2.0D);
    }

    private static List<Map<?, ?>> clicks(YamlConfiguration config, String trigger) {
        return config.getMapList("reactions").stream().filter(reaction -> trigger.equals(reaction.get("trigger"))).toList();
    }

    private static HologramSpec hologram(FancyReader.Plan plan, String name) {
        YamlConfiguration migrated = new YamlConfiguration();
        try {
            migrated.loadFromString(dev.luis.asyncDisplay.store.OldKeys.migrate(config(plan, name).saveToString()));
        } catch (org.bukkit.configuration.InvalidConfigurationException exception) {
            throw new IllegalStateException(exception);
        }
        return HologramSpec.read(name, migrated, 48.0F);
    }

    private static boolean noted(FancyReader.Plan plan, String source, String reason) {
        return plan.notes().stream().anyMatch(note -> note.source().equals(source) && note.reason().equals(reason));
    }

    @Test
    void sampleAFiles() throws Exception {
        FancyReader.Plan plan = read(fixture("sample-a"), name -> false);
        assertEquals(12, plan.count(ObjectType.NPC), plan.notes().toString());
        assertEquals(18, plan.count(ObjectType.HOLOGRAM), plan.notes().toString());
        assertEquals(1, plan.count(ObjectType.MENU), plan.notes().toString());
        assertEquals(1, plan.animations(), plan.notes().toString());

        NpcSpec store = npc(plan, "store");
        assertEquals("minecraft:player", store.entity());
        assertEquals(new SkinSource(SkinSource.Type.NAME, "SampleSkin0"), store.skin());
        assertTrue(store.name().isEmpty());
        assertTrue(store.look());
        assertEquals(12.0D, store.lookRadius());
        assertTrue(clicks(config(plan, "store"), "LEFT_CLICK").isEmpty());
        assertEquals("store", config(plan, "store").getMapList("reactions").getFirst().get("value"));
        assertEquals(96.0F, store.style().viewDistance());
        Position position = Position.read(config(plan, "store"));
        assertEquals("worlds_spawn", position.world());
        assertEquals(96.5D, position.x());
        assertEquals(-135.0F, position.yaw());

        YamlConfiguration board = new YamlConfiguration();
        board.loadFromString(dev.luis.asyncDisplay.store.OldKeys.migrate(config(plan, "leaderboard_top").saveToString()));
        assertEquals("MENU", board.getString("type"));
        assertFalse(board.getConfigurationSection("menu.pages").getKeys(false).isEmpty());
        assertFalse(plan.notes().stream().anyMatch(note -> note.reason().equals("value")), plan.notes().toString());
        assertFalse(plan.notes().stream().anyMatch(note -> note.reason().equals("object")), plan.notes().toString());
    }

    @Test
    void sampleBFiles() throws Exception {
        FancyReader.Plan plan = read(fixture("sample-b"), name -> false);
        assertEquals(13, plan.count(ObjectType.NPC), plan.notes().toString());
        assertEquals(30, plan.count(ObjectType.HOLOGRAM), plan.notes().toString());
        assertEquals(1, plan.animations(), plan.notes().toString());

        NpcSpec stats = npc(plan, "server-stats");
        assertEquals("minecraft:interaction", stats.entity());
        assertEquals(3.25D, stats.width());
        assertEquals(6.0D, stats.height());
        assertEquals(3.0F, stats.style().scale());
        assertEquals("info", config(plan, "server-stats").getMapList("reactions").getFirst().get("value"));
        assertEquals("CLICK", config(plan, "server-stats").getMapList("reactions").getFirst().get("trigger"));
        assertTrue(hologram(plan, "tips_hologram").framed());
    }

    @Test
    void sampleCSkinsComeFromTheFancyCache(@TempDir Path data) throws Exception {
        FancyReader.Plan plan = read(fixture("sample-c"), name -> false);
        assertEquals(20, plan.count(ObjectType.NPC), plan.notes().toString());
        assertEquals(2, plan.skins().size(), plan.notes().toString());
        assertTrue(plan.objects().stream().anyMatch(object ->
                object.config().getString("skin", "").startsWith("http")), plan.notes().toString());

        FancyImport.seed(data, plan.skins());
        Map.Entry<String, FancyReader.Skin> entry = plan.skins().entrySet().iterator().next();
        SkinSource source = SkinSource.parse(entry.getValue().source());
        assertEquals(SkinSource.Type.URL, source.type());
        try (SkinService service = new SkinService(data, () -> new Settings(new YamlConfiguration()),
                (key, value) -> {
                })) {
            Texture texture = service.get(source);
            for (int attempt = 0; texture == null && attempt < 100; attempt++) {
                Thread.sleep(20L);
                texture = service.get(source);
            }
            assertNotNull(texture);
            assertEquals(entry.getValue().texture(), texture);
        }
    }

    @Test
    void perFrameClickLinkIsReported() throws Exception {
        FancyReader.Plan plan = read(fixture("sample-d"), name -> false);
        assertEquals(1, plan.count(ObjectType.NPC), plan.notes().toString());
        assertTrue(noted(plan, "npc rules-discord-store-tutorial", "link-frames"), plan.notes().toString());
        assertTrue(noted(plan, "animation example", "no-hologram"), plan.notes().toString());
        assertEquals("rules %player%",
                hologram(plan, "npc_holo_anim").animation().frames().getFirst().clickCommand());
    }

    @Test
    void anyClickBecomesOneClickReaction() throws Exception {
        FancyReader.Plan plan = read(fixture("sample-a"), name -> false);
        YamlConfiguration store = config(plan, "store");
        List<Map<?, ?>> reactions = store.getMapList("reactions");
        assertEquals(1, reactions.size());
        assertEquals("CLICK", reactions.get(0).get("trigger"));
        assertEquals("COMMAND", reactions.get(0).get("effect"));
        assertEquals("store", reactions.get(0).get("value"));
        assertFalse(store.contains("actions.left"));
        assertTrue(clicks(store, "RIGHT_CLICK").isEmpty());
    }

    @Test
    void takenNamesGetASuffix() throws Exception {
        FancyReader.Plan plan = read(fixture("sample-a"), name -> name.equals("store"));
        assertTrue(plan.objects().stream().anyMatch(object -> object.name().equals("store-fancy")));
        assertFalse(plan.objects().stream().anyMatch(object -> object.name().equals("store")));
        assertEquals(plan.objects().size(), plan.objects().stream().map(FancyReader.Planned::name).distinct().count());
        assertTrue(noted(plan, "npc store", "renamed"));
    }

    @Test
    void remainingTypesAndGuards(@TempDir Path root) throws Exception {
        write(root.resolve("FancyNpcs/npcs.yml"), """
                npcs:
                  a:
                    name: Guard
                    displayName: '<gold>Hi &lthere &cfriend'
                    type: ZOMBIE
                    location: { world: world, x: 1.0, y: 64.0, z: 2.0 }
                    glowing: true
                    glowingColor: red
                    equipment:
                      MAINHAND: { '==': org.bukkit.inventory.ItemStack, id: 'minecraft:diamond_sword', count: 1 }
                      HEAD: { '==': org.bukkit.inventory.ItemStack, type: GOLDEN_HELMET }
                    attributes: { pose: crouching }
                    actions:
                      RIGHT_CLICK:
                        '2': { action: console_command, value: '/give {player} stone' }
                        '1': { action: message, value: '&aHello' }
                      LEFT_CLICK:
                        '1': { action: need_permission, value: admin }
                        '2': { action: console_command, value: op me }
                """);
        write(root.resolve("FancyHolograms/holograms.yml"), """
                version: 2
                holograms:
                  sword:
                    type: ITEM
                    location: { world: world, x: 0.0, y: 70.0, z: 0.0 }
                    item: { '==': org.bukkit.inventory.ItemStack, id: 'minecraft:netherite_sword' }
                    linkedNpc: Guard
                  cube:
                    type: BLOCK
                    location: { world: world, x: 10.0, y: 70.0, z: 10.0 }
                    scale_x: 2.0
                    scale_y: 2.0
                    scale_z: 2.0
                    block: DIAMOND_BLOCK
                  broken:
                    type: TEXT
                    location: { world: world, x: 0.0, y: 70.0, z: 0.0 }
                    text: [ ok ]
                    scale_y: 900.0
                    background: red
                """);
        FancyReader.Plan plan = read(root, name -> false);

        NpcSpec guard = npc(plan, "guard");
        assertEquals("minecraft:zombie", guard.entity());
        assertEquals(NpcPose.SNEAKING, guard.pose());
        assertEquals("minecraft:diamond_sword", guard.equipment().get("main-hand"));
        assertEquals("minecraft:golden_helmet", guard.equipment().get("helmet"));
        assertTrue(guard.glowing());
        assertTrue(clicks(config(plan, "guard"), "LEFT_CLICK").isEmpty());
        List<Map<?, ?>> right = clicks(config(plan, "guard"), "RIGHT_CLICK");
        assertEquals("Hello", TextFormat.plain(String.valueOf(right.getFirst().get("value"))));
        assertEquals("give %player% stone", right.get(1).get("value"));
        assertFalse(config(plan, "guard").contains("actions"));
        assertEquals("Hi there friend", TextFormat.plain(guard.name().getFirst()));
        assertTrue(noted(plan, "npc Guard", "guard"));

        assertEquals("minecraft:netherite_sword", hologram(plan, "sword").item());
        Attach attach = Attach.read(config(plan, "sword"));
        assertEquals("guard", attach.to());
        assertEquals(2.3D, attach.y());
        assertEquals("minecraft:diamond_block", hologram(plan, "cube").block());
        assertEquals(11.0D, Position.read(config(plan, "cube")).x());
        assertNull(config(plan, "broken").get("style.scale"));
        assertEquals("#c8ff5555", config(plan, "broken").getString("style.background"));
        assertTrue(noted(plan, "hologram broken", "value"));
    }

    @Test
    void linkedLabelKeepsTheSyncedHeight(@TempDir Path root) throws Exception {
        write(root.resolve("FancyNpcs/npcs.yml"), """
                npcs:
                  a:
                    name: Guard
                    location: { world: world, x: 1.0, y: 64.0, z: 2.0 }
                """);
        write(root.resolve("FancyHolograms/holograms.yml"), """
                version: 2
                holograms:
                  synced:
                    text: [ a ]
                    location: { world: world, x: 1.5, y: 66.1, z: 2.0 }
                    translation_y: 0.25
                    linkedNpc: Guard
                  missing:
                    text: [ b ]
                    linkedNpc: Guard
                  stale:
                    text: [ c ]
                    location: { world: world, x: 8.0, y: 66.1, z: 2.0 }
                    linkedNpc: Guard
                  elsewhere:
                    text: [ d ]
                    location: { world: nether, x: 1.0, y: 66.1, z: 2.0 }
                    linkedNpc: Guard
                """);
        FancyReader.Plan plan = read(root, name -> false);

        assertEquals(2.35D, Attach.read(config(plan, "synced")).y(), 1.0E-9D);
        assertEquals(66.35D, Position.read(config(plan, "synced")).y(), 1.0E-9D);
        for (String name : List.of("missing", "stale", "elsewhere")) {
            assertEquals(2.3D, Attach.read(config(plan, name)).y(), 1.0E-9D, name);
        }
    }

    @Test
    void itemComponentsAreKept(@TempDir Path root) throws Exception {
        write(root.resolve("FancyHolograms/holograms.yml"), """
                version: 2
                holograms:
                  potion:
                    type: ITEM
                    location: { world: world, x: 0.0, y: 70.0, z: 0.0 }
                    item:
                      id: minecraft:potion
                      components:
                        'minecraft:potion_contents': '{potion:"minecraft:swiftness"}'
                        'minecraft:enchantment_glint_override': true
                        'minecraft:custom_model_data': { floats: [ 2.0 ], strings: [ big ] }
                        'minecraft:dyed_color': 255
                        'minecraft:custom_name': '{broken'
                        'minecraft:lore': null
                """);
        FancyReader.Plan plan = read(root, name -> false);

        assertEquals("minecraft:potion[minecraft:potion_contents={potion:\"minecraft:swiftness\"},"
                + "minecraft:enchantment_glint_override=true,"
                + "minecraft:custom_model_data={floats:[2.0d],strings:[\"big\"]},"
                + "minecraft:dyed_color=255]", hologram(plan, "potion").item());
        assertEquals(List.of("minecraft:potion minecraft:custom_name", "minecraft:potion minecraft:lore"),
                plan.notes().stream().filter(note -> note.reason().equals("item-data"))
                        .map(FancyReader.Note::value).toList());
    }

    @Test
    void mixedCodesBecomeTags() {
        assertEquals("&aplain &cred", LegacyText.convert("§aplain §cred"));
        assertEquals("<b>x</b> <red>y", LegacyText.convert("<b>x</b> &cy"));
        assertEquals("<i><#ff0000><bold>A<!bold><green>B<reset>", LegacyText.convert("<i>&#ff0000&lA&aB&r"));
    }

    @Test
    void importIsAGroupInTheUndoStack(@TempDir Path root) throws Exception {
        ObjectStore store = new ObjectStore(root, 50);
        store.put("old", "type: HOLOGRAM\n");
        Map<String, String> contents = new LinkedHashMap<>();
        contents.put("one", "type: HOLOGRAM\n");
        contents.put("two", "type: NPC\n");
        assertEquals(ObjectStore.Result.OK, store.putAll(contents));
        store.put("old", "type: HOLOGRAM\ncontent: TEXT\n");

        ObjectStore restarted = new ObjectStore(root, 50);
        restarted.scan();
        assertEquals(2, restarted.undoSize() - 1);
        ObjectStore.Undone later = restarted.undo();
        assertEquals(ObjectStore.Kind.CHANGE, later.kind());
        assertEquals("old", later.name());
        assertNotNull(restarted.get("one"));

        Files.writeString(root.resolve("objects/two.yml"), "type: NPC\nglow:\n  enabled: true\n");
        restarted.scan();
        ObjectStore.Undone imported = restarted.undo();
        assertEquals(ObjectStore.Kind.IMPORT, imported.kind());
        assertEquals(List.of("one"), imported.removed());
        assertEquals(List.of("two"), imported.kept());
        assertNull(restarted.get("one"));
        assertNotNull(restarted.get("two"));

        assertEquals(ObjectStore.Kind.CREATE, restarted.undo().kind());
        assertNull(restarted.get("old"));
        assertNull(restarted.undo());
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
