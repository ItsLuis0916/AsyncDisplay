package dev.luis.asyncDisplay.stats;

import java.util.Base64;

final class Uniques {

    static final int BITS = 10;
    static final int SIZE = 1 << BITS;

    private final byte[] registers;

    Uniques() {
        this.registers = new byte[SIZE];
    }

    private Uniques(byte[] registers) {
        this.registers = registers;
    }

    static Uniques decode(String raw) {
        if (raw == null || raw.isEmpty()) return new Uniques();
        try {
            byte[] bytes = Base64.getDecoder().decode(raw);
            return bytes.length == SIZE ? new Uniques(bytes) : new Uniques();
        } catch (IllegalArgumentException exception) {
            return new Uniques();
        }
    }

    synchronized void add(long hash) {
        int index = (int) (hash >>> (Long.SIZE - BITS));
        byte rank = (byte) Math.min(Long.numberOfLeadingZeros(hash << BITS | 1L << (BITS - 1)) + 1, Byte.MAX_VALUE);
        if (registers[index] < rank) registers[index] = rank;
    }

    synchronized long estimate() {
        double sum = 0.0D;
        int empty = 0;
        for (byte register : registers) {
            sum += Math.scalb(1.0D, -register);
            if (register == 0) empty++;
        }
        double raw = 0.7213D / (1.0D + 1.079D / SIZE) * SIZE * SIZE / sum;
        if (raw <= 2.5D * SIZE && empty > 0) return Math.round(SIZE * Math.log((double) SIZE / empty));
        return Math.round(raw);
    }

    synchronized String encode() {
        return Base64.getEncoder().encodeToString(registers);
    }
}
