package dev.luis.asyncDisplay.image;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageTest {

    @TempDir
    Path folder;

    @Test
    void qrCapacityMatchesTheStandardForLevelM() {
        int[] bytes = {14, 26, 42, 62, 84, 106, 122, 152, 180, 213};
        for (int version = 1; version <= QrCode.MAX_VERSION; version++) {
            assertEquals(bytes[version - 1], QrCode.capacity(version), "version " + version);
        }
        assertEquals(1, QrCode.version(14));
        assertEquals(2, QrCode.version(15));
        assertEquals(-1, QrCode.version(214));
    }

    @Test
    void qrHasFinderPatternsAndRejectsLongText() {
        boolean[][] code = QrCode.encode("https://example.com");
        assertEquals(25, code.length);
        for (int[] corner : new int[][]{{0, 0}, {0, 18}, {18, 0}}) {
            for (int i = 0; i < 7; i++) {
                assertTrue(code[corner[0]][corner[1] + i]);
                assertTrue(code[corner[0] + 6][corner[1] + i]);
                assertTrue(code[corner[0] + i][corner[1]]);
            }
            assertTrue(!code[corner[0] + 1][corner[1] + 1] && code[corner[0] + 3][corner[1] + 3]);
        }
        assertTrue(code[25 - 8][8]);
        assertNull(QrCode.encode("x".repeat(214)));
        assertEquals(57, QrCode.encode("y".repeat(213)).length);
    }

    @Test
    void paletteMatchesItsOwnColoursAndKeepsTransparency() {
        assertTrue(MapColors.count() >= 200);
        for (int index = 4; index < 4 + MapColors.count(); index += 7) {
            int rgb = MapColors.rgb((byte) index);
            byte back = MapColors.nearest(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF);
            int found = MapColors.rgb(back);
            for (int shift = 0; shift <= 16; shift += 8) {
                assertTrue(Math.abs((rgb >> shift & 0xFF) - (found >> shift & 0xFF)) <= 8, "index " + index);
            }
        }
        byte[] out = MapColors.convert(new int[]{0x00FFFFFF, 0xFFFFFFFF, 0xFF000000, 0x40FF0000}, 2, 2, true);
        assertEquals(0, out[0]);
        assertEquals(0, out[3]);
        assertNotEquals(out[1], out[2]);
    }

    @Test
    void aReplacedFileUnderTheSameNameShowsTheNewPicture() throws Exception {
        Path file = folder.resolve("a.png");
        BufferedImage picture = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(picture, "png", file.toFile());
        ImageMaps maps = new ImageMaps(folder, new YamlConfiguration(), (object, failure) -> {
        });
        ImageSpec spec = new ImageSpec(ImageSpec.Source.FILE, "a.png", "", "", 1, 1, false);
        ImageMaps.Tiles first = maps.load("a", spec).join();
        assertEquals(first, maps.load("a", spec).join());
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) picture.setRGB(x, y, 0xFFFFFF);
        }
        ImageIO.write(picture, "png", file.toFile());
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 5000L));
        ImageMaps.Tiles second = maps.load("a", spec).join();
        assertNotEquals(first.ids()[0], second.ids()[0]);
        assertNotEquals(first.pixels().get(0)[0], second.pixels().get(0)[0]);
        maps.shutdown();
    }

    @Test
    void tilesSplitRowByRow() {
        byte[] pixels = new byte[256 * 128];
        pixels[0] = 1;
        pixels[128] = 2;
        List<byte[]> tiles = MapColors.tiles(pixels, 2, 1);
        assertEquals(2, tiles.size());
        assertEquals(1, tiles.get(0)[0]);
        assertEquals(2, tiles.get(1)[0]);
    }

    @Test
    void sourceFollowsTheChoiceAndIsEmptyWithoutValue() {
        assertEquals(ImageSpec.Source.QR, ImageSpec.source("qr", "a.png", "", "hi"));
        assertEquals(ImageSpec.Source.FILE, ImageSpec.source("FILE", "a.png", "", "hi"));
        assertEquals(ImageSpec.Source.NONE, ImageSpec.source("URL", "a.png", "", "hi"));
        assertEquals(ImageSpec.Source.URL, ImageSpec.source("", "", "https://x/y.png", ""));
        YamlConfiguration config = new YamlConfiguration();
        config.set("image.source", "QR");
        config.set("image.qr", "hello");
        config.set("image.width", 3);
        ImageSpec spec = ImageSpec.read(config);
        assertEquals(3, spec.width());
        assertEquals(2, spec.limit(2).width());
        assertNotEquals(spec.key(), spec.limit(2).key());
    }

    @Test
    void layoutFacesTheYawAndGrowsUpAndRight() {
        assertEquals(ImageLayout.SOUTH, ImageLayout.facing(0.0F));
        assertEquals(ImageLayout.WEST, ImageLayout.facing(90.0F));
        assertEquals(ImageLayout.NORTH, ImageLayout.facing(-180.0F));
        assertEquals(ImageLayout.EAST, ImageLayout.facing(-90.0F));
        ImageLayout south = ImageLayout.of(10.4D, 64.2D, -3.5D, ImageLayout.SOUTH, 2, 2);
        assertArrayEquals(new int[]{10, 65, -4}, south.block(0, 0));
        assertArrayEquals(new int[]{11, 64, -4}, south.block(1, 1));
        ImageLayout north = south.facing(ImageLayout.NORTH);
        assertArrayEquals(new int[]{9, 64, -4}, north.block(1, 1));
        double[] box = south.box();
        assertEquals(10.0D, box[0], 1.0E-9);
        assertEquals(12.0D, box[3], 1.0E-9);
        assertEquals(66.0D, box[4], 1.0E-9);
        assertTrue(box[5] - box[2] < 0.1D);
    }

    @Test
    void turningKeepsItsSideUntilTheOtherAxisClearlyWins() {
        assertEquals(ImageLayout.EAST, ImageLayout.toward(5.0D, 1.0D, ImageLayout.SOUTH));
        assertEquals(ImageLayout.SOUTH, ImageLayout.toward(5.0D, 4.5D, ImageLayout.SOUTH));
        assertEquals(ImageLayout.EAST, ImageLayout.toward(4.5D, 5.0D, ImageLayout.EAST));
        assertEquals(ImageLayout.NORTH, ImageLayout.toward(1.0D, -5.0D, ImageLayout.EAST));
    }

    @Test
    void qrCanvasIsBlackOnWhiteAndCentred() {
        int[] argb = ImageMaps.qr("hi", 128, 128);
        assertEquals(0xFFFFFFFF, argb[0]);
        int dark = 0;
        for (int pixel : argb) if (pixel == 0xFF000000) dark++;
        assertTrue(dark > 1000);
    }

    @Test
    void fitKeepsTheAspectWithTransparentBars() {
        BufferedImage wide = new BufferedImage(400, 100, BufferedImage.TYPE_INT_RGB);
        int[] argb = ImageMaps.fit(wide, 128, 128);
        assertEquals(0, argb[0] >>> 24);
        assertEquals(0xFF, argb[64 * 128 + 64] >>> 24);
    }

    @Test
    void filesStayInsideTheFolderAndLoadIntoTiles() throws Exception {
        BufferedImage red = new BufferedImage(64, 32, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 64; x++) for (int y = 0; y < 32; y++) red.setRGB(x, y, 0xFF0000);
        ImageIO.write(red, "png", folder.resolve("red.png").toFile());
        Files.writeString(folder.resolve("notes.txt"), "x");
        assertEquals(List.of("red.png"), ImageMaps.files(folder));

        ImageMaps maps = new ImageMaps(folder, new YamlConfiguration(), (name, failure) -> {
        });
        try {
            ImageMaps.Tiles tiles = maps.load("a", spec("red.png", 2, 1)).join();
            assertEquals(2, tiles.pixels().size());
            assertNotEquals(tiles.ids()[0], tiles.ids()[1]);
            assertTrue(MapColors.rgb(tiles.pixels().get(0)[64 * 128 + 64]) >> 16 > 150);
            assertEquals(tiles, maps.load("b", spec("red.png", 2, 1)).join());
            CompletionException outside = assertThrows(CompletionException.class,
                    () -> maps.load("c", spec("../red.png", 1, 1)).join());
            assertEquals("image.missing", ((ImageMaps.Failure) outside.getCause()).key());
            assertTrue(maps.mark(java.util.UUID.randomUUID(), 5));
        } finally {
            maps.shutdown();
        }
    }

    @Test
    void aFailedImageIsTriedAgainLaterAndWarnsOnce() {
        long[] now = {1_000L};
        List<String> warned = new java.util.ArrayList<>();
        ImageMaps maps = new ImageMaps(folder, new YamlConfiguration(), (name, failure) -> warned.add(name),
                () -> now[0]);
        try {
            ImageSpec missing = spec("later.png", 1, 1);
            for (long seconds : new long[]{30L, 60L, 120L, 240L, 480L, 600L, 600L}) {
                assertThrows(CompletionException.class, () -> maps.load("a", missing).join());
                now[0] += seconds * 1000L - 1L;
                assertFalse(maps.due(missing), "before " + seconds);
                now[0] += 1L;
                assertTrue(maps.due(missing), "after " + seconds);
            }
            assertEquals(List.of("a"), warned);
        } finally {
            maps.shutdown();
        }
    }

    @Test
    void everyPictureOfTheSameSourcePicksUpALaterLoad() throws Exception {
        long[] now = {1_000L};
        ImageMaps maps = new ImageMaps(folder, new YamlConfiguration(), (name, failure) -> {
        }, () -> now[0]);
        try {
            ImageSpec later = spec("shared.png", 1, 1);
            assertThrows(CompletionException.class, () -> maps.load("a", later).join());
            ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png",
                    folder.resolve("shared.png").toFile());
            now[0] += 30_000L;
            maps.load("a", later).join();
            assertTrue(maps.due(later));
        } finally {
            maps.shutdown();
        }
    }

    @Test
    void noRetryWithoutAWaitTime() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("images.retry-seconds", 0);
        long[] now = {1_000L};
        ImageMaps maps = new ImageMaps(folder, config, (name, failure) -> {
        }, () -> now[0]);
        try {
            ImageSpec missing = spec("never.png", 1, 1);
            assertThrows(CompletionException.class, () -> maps.load("a", missing).join());
            now[0] += 86_400_000L;
            assertFalse(maps.due(missing));
        } finally {
            maps.shutdown();
        }
    }

    private static ImageSpec spec(String file, int width, int height) {
        return new ImageSpec(ImageSpec.Source.FILE, file, "", "", width, height, true);
    }
}
