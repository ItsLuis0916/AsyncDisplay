package dev.luis.asyncDisplay.image;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class QrCode {

    public static final int MAX_VERSION = 10;
    private static final int[] ECC_PER_BLOCK = {-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26};
    private static final int[] BLOCKS = {-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5};
    private static final int FORMAT_MEDIUM = 0;

    private final int size;
    private final boolean[][] modules;
    private final boolean[][] function;

    private QrCode(int version) {
        size = version * 4 + 17;
        modules = new boolean[size][size];
        function = new boolean[size][size];
    }

    public static boolean[][] encode(String text) {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        int version = version(data.length);
        if (version < 0) return null;
        QrCode code = new QrCode(version);
        code.functionPatterns(version);
        code.codewords(interleave(version, pad(version, data)));
        int best = 0;
        int lowest = Integer.MAX_VALUE;
        for (int mask = 0; mask < 8; mask++) {
            code.mask(mask);
            code.format(mask);
            int penalty = code.penalty();
            if (penalty < lowest) {
                lowest = penalty;
                best = mask;
            }
            code.mask(mask);
        }
        code.mask(best);
        code.format(best);
        return code.modules;
    }

    public static int capacity(int version) {
        return (dataCodewords(version) * 8 - 4 - countBits(version)) / 8;
    }

    static int version(int bytes) {
        for (int version = 1; version <= MAX_VERSION; version++) {
            if (bytes <= capacity(version)) return version;
        }
        return -1;
    }

    private static int countBits(int version) {
        return version < 10 ? 8 : 16;
    }

    static int rawModules(int version) {
        int result = (16 * version + 128) * version + 64;
        if (version >= 2) {
            int align = version / 7 + 2;
            result -= (25 * align - 10) * align - 55;
            if (version >= 7) result -= 36;
        }
        return result;
    }

    static int dataCodewords(int version) {
        return rawModules(version) / 8 - ECC_PER_BLOCK[version] * BLOCKS[version];
    }

    private static byte[] pad(int version, byte[] data) {
        int capacity = dataCodewords(version);
        Bits bits = new Bits();
        bits.add(4, 4);
        bits.add(data.length, countBits(version));
        for (byte b : data) bits.add(b & 0xFF, 8);
        bits.add(0, Math.min(4, capacity * 8 - bits.length));
        bits.add(0, (8 - bits.length % 8) % 8);
        for (int pad = 0xEC; bits.length < capacity * 8; pad ^= 0xEC ^ 0x11) bits.add(pad, 8);
        return bits.bytes();
    }

    private static byte[] interleave(int version, byte[] data) {
        int blocks = BLOCKS[version];
        int eccLength = ECC_PER_BLOCK[version];
        int raw = rawModules(version) / 8;
        int shortBlocks = blocks - raw % blocks;
        int shortLength = raw / blocks;
        byte[] divisor = divisor(eccLength);
        byte[][] split = new byte[blocks][];
        for (int i = 0, k = 0; i < blocks; i++) {
            byte[] part = Arrays.copyOfRange(data, k, k + shortLength - eccLength + (i < shortBlocks ? 0 : 1));
            k += part.length;
            byte[] block = Arrays.copyOf(part, shortLength + 1);
            byte[] ecc = remainder(part, divisor);
            System.arraycopy(ecc, 0, block, block.length - eccLength, ecc.length);
            split[i] = block;
        }
        byte[] result = new byte[raw];
        for (int i = 0, k = 0; i < split[0].length; i++) {
            for (int j = 0; j < split.length; j++) {
                if (i != shortLength - eccLength || j >= shortBlocks) result[k++] = split[j][i];
            }
        }
        return result;
    }

    private static byte[] divisor(int degree) {
        byte[] result = new byte[degree];
        result[degree - 1] = 1;
        int root = 1;
        for (int i = 0; i < degree; i++) {
            for (int j = 0; j < result.length; j++) {
                result[j] = (byte) multiply(result[j] & 0xFF, root);
                if (j + 1 < result.length) result[j] ^= result[j + 1];
            }
            root = multiply(root, 0x02);
        }
        return result;
    }

    private static byte[] remainder(byte[] data, byte[] divisor) {
        byte[] result = new byte[divisor.length];
        for (byte b : data) {
            int factor = (b ^ result[0]) & 0xFF;
            System.arraycopy(result, 1, result, 0, result.length - 1);
            result[result.length - 1] = 0;
            for (int i = 0; i < result.length; i++) result[i] ^= (byte) multiply(divisor[i] & 0xFF, factor);
        }
        return result;
    }

    private static int multiply(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    private void set(int x, int y, boolean dark) {
        modules[y][x] = dark;
        function[y][x] = true;
    }

    private void functionPatterns(int version) {
        for (int i = 0; i < size; i++) {
            set(6, i, i % 2 == 0);
            set(i, 6, i % 2 == 0);
        }
        finder(3, 3);
        finder(size - 4, 3);
        finder(3, size - 4);
        int[] align = alignment(version);
        for (int i = 0; i < align.length; i++) {
            for (int j = 0; j < align.length; j++) {
                boolean corner = i == 0 && j == 0 || i == 0 && j == align.length - 1 || i == align.length - 1 && j == 0;
                if (!corner) alignmentAt(align[i], align[j]);
            }
        }
        format(0);
        if (version < 7) return;
        int rem = version;
        for (int i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
        long bits = (long) version << 12 | rem;
        for (int i = 0; i < 18; i++) {
            boolean bit = (bits >>> i & 1) != 0;
            int a = size - 11 + i % 3;
            int b = i / 3;
            set(a, b, bit);
            set(b, a, bit);
        }
    }

    private int[] alignment(int version) {
        if (version == 1) return new int[0];
        int count = version / 7 + 2;
        int step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2;
        int[] result = new int[count];
        result[0] = 6;
        for (int i = count - 1, at = size - 7; i >= 1; i--, at -= step) result[i] = at;
        return result;
    }

    private void finder(int x, int y) {
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int distance = Math.max(Math.abs(dx), Math.abs(dy));
                int xx = x + dx;
                int yy = y + dy;
                if (xx >= 0 && xx < size && yy >= 0 && yy < size) set(xx, yy, distance != 2 && distance != 4);
            }
        }
    }

    private void alignmentAt(int x, int y) {
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -2; dx <= 2; dx++) set(x + dx, y + dy, Math.max(Math.abs(dx), Math.abs(dy)) != 1);
        }
    }

    private void format(int mask) {
        int data = FORMAT_MEDIUM << 3 | mask;
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        int bits = (data << 10 | rem) ^ 0x5412;
        for (int i = 0; i <= 5; i++) set(8, i, bit(bits, i));
        set(8, 7, bit(bits, 6));
        set(8, 8, bit(bits, 7));
        set(7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) set(14 - i, 8, bit(bits, i));
        for (int i = 0; i < 8; i++) set(size - 1 - i, 8, bit(bits, i));
        for (int i = 8; i < 15; i++) set(8, size - 15 + i, bit(bits, i));
        set(8, size - 8, true);
    }

    private static boolean bit(int value, int index) {
        return (value >>> index & 1) != 0;
    }

    private void codewords(byte[] data) {
        int i = 0;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int vert = 0; vert < size; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = right - j;
                    boolean upward = ((right + 1) & 2) == 0;
                    int y = upward ? size - 1 - vert : vert;
                    if (!function[y][x] && i < data.length * 8) {
                        modules[y][x] = bit(data[i >>> 3], 7 - (i & 7));
                        i++;
                    }
                }
            }
        }
    }

    private void mask(int mask) {
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean invert = switch (mask) {
                    case 0 -> (x + y) % 2 == 0;
                    case 1 -> y % 2 == 0;
                    case 2 -> x % 3 == 0;
                    case 3 -> (x + y) % 3 == 0;
                    case 4 -> (x / 3 + y / 2) % 2 == 0;
                    case 5 -> x * y % 2 + x * y % 3 == 0;
                    case 6 -> (x * y % 2 + x * y % 3) % 2 == 0;
                    default -> ((x + y) % 2 + x * y % 3) % 2 == 0;
                };
                if (invert && !function[y][x]) modules[y][x] = !modules[y][x];
            }
        }
    }

    private int penalty() {
        int result = 0;
        int dark = 0;
        for (int a = 0; a < size; a++) {
            int rowRun = 1;
            int columnRun = 1;
            for (int b = 1; b < size; b++) {
                rowRun = modules[a][b] == modules[a][b - 1] ? rowRun + 1 : 1;
                if (rowRun == 5) result += 3;
                else if (rowRun > 5) result++;
                columnRun = modules[b][a] == modules[b - 1][a] ? columnRun + 1 : 1;
                if (columnRun == 5) result += 3;
                else if (columnRun > 5) result++;
            }
        }
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (modules[y][x]) dark++;
                if (x == 0 || y == 0) continue;
                boolean color = modules[y][x];
                if (color == modules[y - 1][x] && color == modules[y][x - 1] && color == modules[y - 1][x - 1]) {
                    result += 3;
                }
            }
        }
        int total = size * size;
        int k = (Math.abs(dark * 20 - total * 10) + total - 1) / total - 1;
        return result + Math.max(0, k) * 10;
    }

    private static final class Bits {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private int current;
        private int length;

        void add(int value, int count) {
            for (int i = count - 1; i >= 0; i--) {
                current = current << 1 | (value >>> i & 1);
                length++;
                if (length % 8 == 0) {
                    out.write(current);
                    current = 0;
                }
            }
        }

        byte[] bytes() {
            return out.toByteArray();
        }
    }
}
