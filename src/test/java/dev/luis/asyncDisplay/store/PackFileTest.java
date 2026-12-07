package dev.luis.asyncDisplay.store;

import dev.luis.asyncDisplay.object.Position;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackFileTest {

    private static final PackFile.Limits LIMITS = new PackFile.Limits(1_000_000L, 100_000L, 50);
    private static final String OBJECT = "type: HOLOGRAM\ncontent: TEXT\ntext: [hi]\nposition: {x: 1.0, y: 0.0, z: 2.0}\n";

    private static YamlConfiguration info() {
        YamlConfiguration info = new YamlConfiguration();
        info.set("name", "spawn");
        info.set("format", PackFile.FORMAT);
        info.set("origin.yaw", 0.0D);
        return info;
    }

    private static byte[] zip(Map<String, String> entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static PackFile.Pack read(byte[] bytes) throws IOException {
        return PackFile.read(new ByteArrayInputStream(bytes), LIMITS, false);
    }

    private static String refused(byte[] bytes) {
        return assertThrows(PackFile.Refused.class, () -> read(bytes)).key();
    }

    @Test
    void roundTripKeepsEveryPart() throws IOException {
        String skin = "a".repeat(32);
        byte[] bytes = PackFile.write(new PackFile.Pack(info(), Map.of("sign", OBJECT), Map.of(skin, "value: x\n"),
                Map.of("mill", "{}"), "emotes:\n  hop: {length: 4}\n"));
        PackFile.Pack pack = read(bytes);
        assertEquals(OBJECT, pack.objects().get("sign"));
        assertEquals("value: x\n", pack.skins().get(skin));
        assertEquals("{}", pack.models().get("mill"));
        assertTrue(pack.emotes().contains("hop"));
        assertEquals("spawn", pack.info().getString("name"));
    }

    @Test
    void refusesPathsOutsideThePackAndCode() throws IOException {
        String info = info().saveToString();
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "../evil.yml", OBJECT))));
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "objects/../../x.yml", OBJECT))));
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "objects/a/b.yml", OBJECT))));
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "/etc/passwd", "x"))));
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "plugins/evil.jar", "x"))));
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "Evil.class", "x"))));
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "skins/short.yml", "x"))));
        assertEquals("pack.unexpected", refused(zip(Map.of("pack.yml", info, "models/..\\x.json", "x"))));
    }

    @Test
    void refusesTooMuchData() throws IOException {
        String info = info().saveToString();
        String big = "x: " + "a".repeat(200_000) + "\n";
        assertEquals("pack.too-big", refused(zip(Map.of("pack.yml", info, "objects/big.yml", big))));
        Map<String, String> many = new java.util.LinkedHashMap<>();
        many.put("pack.yml", info);
        for (int i = 0; i < 60; i++) many.put("objects/o" + i + ".yml", OBJECT);
        assertEquals("pack.too-big", refused(zip(many)));
    }

    @Test
    void refusesMissingInfoNewerFormatAndBrokenObjects() throws IOException {
        assertEquals("pack.no-info", refused(zip(Map.of("objects/a.yml", OBJECT))));
        YamlConfiguration newer = info();
        newer.set("format", PackFile.FORMAT + 1);
        assertEquals("pack.format", refused(zip(Map.of("pack.yml", newer.saveToString(), "objects/a.yml", OBJECT))));
        assertEquals("pack.damaged",
                refused(zip(Map.of("pack.yml", info().saveToString(), "objects/a.yml", "type: NOPE\n"))));
    }

    @Test
    void infoOnlyStopsAfterPackYml() throws IOException {
        byte[] bytes = PackFile.write(new PackFile.Pack(info(), Map.of("sign", OBJECT), Map.of(), Map.of(), ""));
        PackFile.Pack pack = PackFile.read(new ByteArrayInputStream(bytes), LIMITS, true);
        assertTrue(pack.objects().isEmpty());
        assertEquals("spawn", pack.info().getString("name"));
    }

    @Test
    void fileNamesStayInsideThePacksFolder() {
        assertEquals("spawn", PackFile.fileName("Spawn.zip"));
        assertNull(PackFile.fileName("../spawn"));
        assertNull(PackFile.fileName("a/b"));
        assertNull(PackFile.fileName(""));
        assertFalse(PackFile.shown("<click:run_command:/op x>").contains("<"));
    }

    @Test
    void exportIsRelativeAndImportTurnsWithTheViewer() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("path.points", List.of("12 64 10 500"));
        config.set("attach.offset.x", 0.0D);
        config.set("attach.offset.y", 2.0D);
        config.set("attach.offset.z", 1.0D);
        PackFile.Origin origin = PackFile.origin(List.of(new Position("world", 10, 64, 10, 0, 0),
                new Position("world", 12, 66, 14, 0, 0)), 0.0F);
        assertEquals(11.0D, origin.x());
        assertEquals(64.0D, origin.y());
        assertEquals(12.0D, origin.z());

        PackFile.relative(config, new Position("world", 11, 64, 14, 0, 0), origin);
        assertFalse(config.contains("position.world"));
        assertEquals(2.0D, config.getDouble("position.z"));
        assertEquals(List.of("1.0 0.0 -2.0 500"), config.getStringList("path.points"));

        PackFile.place(config, new Position("other", 100, 70, 100, 0, 0), 90.0F);
        assertEquals("other", config.getString("position.world"));
        assertEquals(98.0D, config.getDouble("position.x"), 1e-6);
        assertEquals(100.0D, config.getDouble("position.z"), 1e-6);
        assertEquals(70.0D, config.getDouble("position.y"), 1e-6);
        assertEquals(90.0D, config.getDouble("position.yaw"), 1e-6);
        assertEquals(List.of("102.0 70.0 101.0 500"), config.getStringList("path.points"));
        assertEquals(-1.0D, config.getDouble("attach.offset.x"), 1e-6);
        assertEquals(0.0D, config.getDouble("attach.offset.z"), 1e-6);
        assertEquals(2.0D, config.getDouble("attach.offset.y"), 1e-6);
    }

    @Test
    void turnSnapsToTheStep() {
        assertEquals(90.0F, PackFile.turn(80.0F, 0.0F, 90.0F));
        assertEquals(-90.0F, PackFile.turn(-100.0F, 0.0F, 90.0F));
        assertEquals(-180.0F, PackFile.turn(0.0F, 180.0F, 90.0F));
        assertEquals(37.0F, PackFile.turn(37.0F, 0.0F, 0.0F));
    }

    @Test
    void conflictingNamesGetASuffix() {
        Set<String> taken = Set.of("sign", "sign-2", "lamp");
        Map<String, String> names = PackFile.renames(List.of("sign", "lamp", "tree"), taken::contains, 48);
        assertEquals("sign-3", names.get("sign"));
        assertEquals("lamp-2", names.get("lamp"));
        assertEquals("tree", names.get("tree"));
        String longName = "a".repeat(48);
        assertTrue(PackFile.renames(List.of(longName), Set.of(longName)::contains, 48).get(longName).length() <= 48);
    }

    @Test
    void findsOwnEmotesAndConsoleCommands() {
        YamlConfiguration npc = new YamlConfiguration();
        npc.set("emote.idle", "my_hop");
        npc.set("reactions.a.effect", "EMOTE");
        npc.set("reactions.a.value", "wave");
        npc.set("emote.idle-pool.emotes", List.of("spin-twice"));
        assertEquals(Set.of("my-hop", "spin-twice"),
                PackFile.usedEmotes(List.of(npc), Set.of("my-hop", "spin-twice", "unused")));
        assertFalse(PackFile.console(npc));
        npc.set("actions.right", List.of("console: give {player} diamond"));
        assertTrue(PackFile.console(npc));
    }

    @Test
    void newEmotesAreInsertedWithoutRewritingTheFile() throws Exception {
        String block = "emotes:\n  hop:\n    length: 20\n";
        String file = "# my emotes\ndefault-ease: LINEAR\nemotes:\n  wave:\n    length: 44 # keep\n";
        String merged = PackFile.insertEmotes(file, block);
        assertTrue(merged.startsWith("# my emotes\ndefault-ease: LINEAR\nemotes:\n  hop:\n    length: 20\n"));
        assertTrue(merged.endsWith("  wave:\n    length: 44 # keep\n"));

        String wide = PackFile.insertEmotes("emotes:\n    wave:\n        length: 44\n", block);
        YamlConfiguration parsed = new YamlConfiguration();
        parsed.loadFromString(wide);
        assertEquals(20, parsed.getInt("emotes.hop.length"));
        assertEquals(44, parsed.getInt("emotes.wave.length"));

        assertEquals("other: 1\n" + block, PackFile.insertEmotes("other: 1", block));
        assertNull(PackFile.insertEmotes("emotes: {}\n", block));
    }

    @Test
    void restorePutsBackTheEmotesFileAsItWas(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        java.nio.file.Path file = dir.resolve("emotes.yml");
        java.nio.file.Files.writeString(file, "emotes: {added: {}}");
        PackFile.restore(file, null);
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(file));
        PackFile.restore(file, "emotes: {}");
        org.junit.jupiter.api.Assertions.assertEquals("emotes: {}", java.nio.file.Files.readString(file));
    }
}
